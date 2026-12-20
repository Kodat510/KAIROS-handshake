package com.kairos.handshake

import android.content.Context
import android.os.Handler
import androidx.core.content.edit
import android.os.Looper
import com.kairos.handshake.audio.AudioCapture
import com.kairos.handshake.audio.Enroller
import com.kairos.handshake.audio.ModelHub
import com.kairos.handshake.audio.VoiceStore
import com.kairos.handshake.camera.PhotoStore
import com.kairos.handshake.listen.ListenService
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.withContext
import com.kairos.handshake.data.AppDatabase
import com.kairos.handshake.data.Contact
import com.kairos.handshake.data.Deal
import com.kairos.handshake.deal.DealEngine
import com.kairos.handshake.deal.DealEvent
import com.kairos.handshake.deal.DealPort
import com.kairos.handshake.deal.Member
import com.kairos.handshake.deal.ReceiverResolver
import com.kairos.handshake.haptics.Pattern
import com.kairos.handshake.link.DirectMessage
import com.kairos.handshake.remind.Notifier
import com.kairos.handshake.remind.ReminderScheduler
import com.kairos.handshake.extract.ExtractionFeed
import com.kairos.handshake.extract.Extractor
import com.kairos.handshake.extract.FunctionGemma
import com.kairos.handshake.identity.IdentityStore
import com.kairos.handshake.haptics.Haptics
import com.kairos.handshake.link.LinkSettings
import com.kairos.handshake.link.NearbyLink
import com.kairos.handshake.link.Phase
import com.kairos.handshake.link.RadioTest
import com.kairos.handshake.link.RosterMember
import com.kairos.handshake.link.TableSession
import com.kairos.handshake.listen.ListenPipeline
import com.kairos.handshake.listen.SelfTest
import com.kairos.handshake.packs.NearbyPackLink
import com.kairos.handshake.packs.PackStore
import com.kairos.handshake.listen.OverlapRule
import com.kairos.handshake.listen.PeerSpeech
import com.kairos.handshake.listen.PeerSpeechLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.kairos.handshake.extract.Lang
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Manual DI: the app's singletons. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val identity = IdentityStore(appContext)

    val linkSettings = LinkSettings(appContext)

    private val nearby = NearbyLink(appContext) { linkSettings.radio.value }

    private val schedule: (Long, () -> Unit) -> Unit = { delayMs, action -> mainHandler.postDelayed(action, delayMs) }

    val table = TableSession(
        link = nearby,
        signer = identity,
        identity = identity::local,
        schedule = schedule,
        onRoster = ::saveContacts,
    ).also { nearby.events = it }

    /** Plain Nearby between two phones, no table. Takes over the radio events while it runs. */
    val radioTest = RadioTest(nearby, shortId = { identity.local().shortId }, schedule = schedule)

    fun startRadioTest() {
        if (table.state.value.phase != Phase.IDLE) return
        nearby.events = radioTest
        radioTest.start()
    }

    fun stopRadioTest() {
        radioTest.stop()
        nearby.events = table
    }

    val haptics = Haptics(appContext)

    /** Model packs on this phone, each file checked against its SHA-256. */
    val packs = PackStore(appContext.filesDir)

    /** Sends packs to, or receives them from, one nearby phone. Only while no table runs. */
    val packLink: NearbyPackLink by lazy { NearbyPackLink(appContext, packs, scope) { identity.local().shortId } }

    val installer = ModelInstaller(appContext, packs)

    val models = ModelHub(appContext.filesDir) { language.value }

    val voice: VoiceStore by lazy { VoiceStore(appContext, database.voice()) }

    private val capture = AudioCapture(appContext)

    val enroller = Enroller(capture, models)

    private val peerSpeech = PeerSpeechLog()

    val listen: ListenPipeline by lazy { ListenPipeline(capture, models, voice, peerSpeech, table, scope) }

    /** FunctionGemma, loaded only when a sentence passes the promise rules. */
    val llm = FunctionGemma(ModelPaths.file(appContext.filesDir, ModelPaths.LLM), appContext.cacheDir, scope)

    private val extractor by lazy { Extractor(llm) }

    /** Debug > Self-test: bundled clips through VAD, speech model and extractor. */
    val selfTest by lazy { SelfTest(appContext.assets, appContext.filesDir, models, extractor) }

    val extraction: ExtractionFeed by lazy {
        ExtractionFeed(
            extractor = extractor,
            sentences = listen.heard.map { it.text to it.startMs },
            rosterNames = { table.state.value.roster.filter { it.id != identity.deviceId }.map { it.name } },
            lang = { language.value },
            scope = scope,
        ).also { feed ->
            feed.onDeal = { result, startMs -> mainHandler.post { propose(result, startMs) } }
        }
    }

    val notifier by lazy { Notifier(appContext) }

    private val _dealEvents = MutableSharedFlow<DealEvent>(extraBufferCapacity = 8)

    /** Cards arriving, deals signed or done: the UI navigates and plays haptics from these. */
    val dealEvents: SharedFlow<DealEvent> = _dealEvents.asSharedFlow()

    private val dealPort = object : DealPort {
        override val myId: String get() = identity.deviceId
        override fun send(memberId: String, message: DirectMessage) = table.sendDirect(memberId, message)
        override fun sign(data: ByteArray) = identity.sign(data)
        override fun publicKeyOf(memberId: String) = table.publicKeyOf(memberId)
        override suspend fun load(dealId: String) = database.deals().get(dealId)
        override suspend fun save(deal: Deal) = database.deals().upsert(deal)
        override suspend fun openDealsWith(memberId: String) = database.deals().openWith(memberId)
        override fun event(event: DealEvent) {
            mainHandler.post { onDealEvent(event) }
        }
    }

    /** The deal protocol. Every call into it happens on the main thread. */
    val deals = DealEngine(dealPort, scope)

    private fun propose(result: com.kairos.handshake.extract.Extraction, startMs: Long) {
        val fields = result.fields ?: return
        val me = identity.deviceId
        val others = table.state.value.roster.filter { it.id != me }.map { Member(it.id, it.name) }
        val receiver = ReceiverResolver.resolve(result.sentence, startMs, others, peerSpeech.recent())
        val due = fields.due
        deals.propose(
            item = fields.item,
            dueIso = due?.at?.toOffsetDateTime()?.toString(),
            clockTime = due?.clockTime ?: false,
            sentence = result.sentence,
            ownerId = me,
            receiverId = receiver?.id,
        )
    }

    private fun onDealEvent(event: DealEvent) {
        when (event) {
            is DealEvent.Arrived -> {
                haptics.play(Pattern.DEAL)
                if (event.fromPeer) {
                    val from = table.nameOfMember(event.card.peerId.orEmpty()).orEmpty()
                    notifier.show(
                        Notifier.CHANNEL_DEALS, event.card.deal.id,
                        appContext.getString(R.string.notify_deal_title, from), event.card.deal.item, event.card.deal.id,
                    )
                }
            }
            is DealEvent.Signed -> {
                notifier.cancel(event.deal.id)
                reminders.schedule(event.deal)
            }
            is DealEvent.Finished -> {
                haptics.play(Pattern.DONE)
                reminders.cancel(event.deal.id)
                notifier.cancel("remind-${event.deal.id}")
            }
            is DealEvent.MeetAgain -> meetAgain(event)
        }
        _dealEvents.tryEmit(event)
    }

    val reminders by lazy { ReminderScheduler(appContext) }

    private val lastMeetAgain = mutableMapOf<String, Long>()

    /** "Priya is nearby. Motor driver due today." At most once per person every [MEET_AGAIN_GAP_MS]. */
    private fun meetAgain(event: DealEvent.MeetAgain) {
        val now = System.currentTimeMillis()
        if (now - (lastMeetAgain[event.peerId] ?: 0L) < MEET_AGAIN_GAP_MS) return
        lastMeetAgain[event.peerId] = now
        val first = event.deals.minBy { it.dueIso ?: "~" }
        val more = event.deals.size - 1
        val text = if (more > 0) appContext.getString(R.string.meet_again_more, first.item, more) else first.item
        notifier.show(
            Notifier.CHANNEL_REMIND, "meet-${event.peerId}",
            appContext.getString(R.string.meet_again_title, nameOf(event.peerId)), text, first.id,
        )
        haptics.play(Pattern.REMIND)
    }

    /** A card to open, from a notification tap. The nav host clears it once shown. */
    val openDeal = MutableStateFlow<String?>(null)

    /** Names of everyone this phone has sat at a table with, for cards and Home. */
    val contacts by lazy {
        database.contacts().observeAll().map { list -> list.associate { it.id to it.name } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())
    }

    fun nameOf(memberId: String): String =
        table.nameOfMember(memberId) ?: contacts.value[memberId] ?: memberId.take(SHORT_ID)

    init {
        // Bundled copies and adb pushes are checked once, in the background.
        scope.launch { packs.verifyPresent() }
        table.onDirect = { memberId, message -> deals.onMessage(memberId, message) }
        // A member linked (again): tell them which deals are open, so a Done made while apart arrives.
        scope.launch {
            var before = emptySet<String>()
            table.state.map { it.linked }.distinctUntilChanged().collect { now ->
                (now - before).forEach { id -> mainHandler.post { deals.onLinked(id) } }
                before = now
            }
        }
        table.onSpeaking = { memberId, message, receivedAt ->
            val (start, end) = OverlapRule.toLocal(message.startMs, message.endMs, message.ts, receivedAt)
            peerSpeech.add(PeerSpeech(memberId, start, end, message.rms, message.ownerMatched))
        }
    }

    val filesDir: File get() = appContext.filesDir

    /** Photos attached to cards, named by their SHA-256. */
    val photos = PhotoStore(appContext.filesDir)

    /** ML Kit image labeling, loaded on the first photo. */
    val labeler: com.kairos.handshake.camera.Labeler by lazy { com.kairos.handshake.camera.MlKitLabeler() }

    /**
     * Settings > Delete all: stops listening, leaves the table, then wipes deals, contacts, enrollment,
     * photos, reminders, settings and the Keystore key pair. Model packs stay (they hold no personal data).
     * The caller closes the app afterwards, so no in-memory state outlives the wipe.
     */
    suspend fun deleteAll() {
        withContext(Dispatchers.Main) {
            appContext.stopService(Intent(appContext, ListenService::class.java))
            listen.stop()
            table.leave()
        }
        database.deals().open().forEach { reminders.cancel(it.id) }
        database.clearAllTables()
        photos.deleteAll()
        // ML Kit's telemetry queue and analytics files: never sent (no INTERNET), but wiped as well.
        appContext.deleteDatabase(TELEMETRY_DB)
        File(appContext.filesDir, MLKIT_FILES).deleteRecursively()
        NotificationManagerCompat.from(appContext).cancelAll()
        identity.delete()
        PREFS_TO_WIPE.forEach { name ->
            appContext.getSharedPreferences(name, Context.MODE_PRIVATE).edit(commit = true) { clear() }
        }
    }

    val modelDir: File get() = ModelPaths.root(filesDir)

    private val prefs = appContext.getSharedPreferences("app", Context.MODE_PRIVATE)

    private val _language = MutableStateFlow(Lang.of(prefs.getString("lang", null)))

    /** The owner's speaking language: picks the speech model and the promise rules. */
    val language: StateFlow<Lang> = _language.asStateFlow()

    /** The speech pack for [lang] is on the phone and verified. */
    fun speechReady(lang: Lang = language.value): Boolean = Pack.byId(lang.code)?.let(packs::ready) ?: false

    fun setLanguage(lang: Lang) {
        prefs.edit { putString("lang", lang.code) }
        _language.value = lang
    }

    /** The packs screen was shown on first run. */
    var firstRunPacksSeen: Boolean
        get() = prefs.getBoolean("packs_seen", false)
        set(value) = prefs.edit { putBoolean("packs_seen", value) }

    val versionName: String = BuildConfig.VERSION_NAME

    val versionCode: Int = BuildConfig.VERSION_CODE

    private companion object {
        const val SHORT_ID = 6
        const val MEET_AGAIN_GAP_MS = 3 * 60 * 60 * 1000L
        val PREFS_TO_WIPE = listOf("app", "voice", "link", "com.google.mlkit.internal")
        const val TELEMETRY_DB = "com.google.android.datatransport.events"
        const val MLKIT_FILES = "com.google.mlkit.acceleration"
    }

    /** Every roster member is a trusted contact, for meet-again later. */
    private fun saveContacts(members: List<RosterMember>) {
        val myId = identity.deviceId
        val now = System.currentTimeMillis()
        scope.launch {
            members.filter { it.id != myId }.forEach {
                database.contacts().upsert(Contact(it.id, it.name, it.pub, trusted = true, pairedAt = now))
            }
        }
    }
}
