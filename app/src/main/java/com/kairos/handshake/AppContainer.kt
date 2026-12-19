package com.kairos.handshake

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.kairos.handshake.audio.AudioCapture
import com.kairos.handshake.audio.Enroller
import com.kairos.handshake.audio.ModelHub
import com.kairos.handshake.audio.VoiceStore
import com.kairos.handshake.data.AppDatabase
import com.kairos.handshake.data.Contact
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
import com.kairos.handshake.listen.OverlapRule
import com.kairos.handshake.listen.PeerSpeech
import com.kairos.handshake.listen.PeerSpeechLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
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

    val installer = ModelInstaller(appContext)

    val models = ModelHub(appContext.filesDir)

    val voice: VoiceStore by lazy { VoiceStore(appContext, database.voice()) }

    private val capture = AudioCapture(appContext)

    val enroller = Enroller(capture, models)

    private val peerSpeech = PeerSpeechLog()

    val listen: ListenPipeline by lazy { ListenPipeline(capture, models, voice, peerSpeech, table, scope) }

    /** FunctionGemma, loaded only when a sentence passes the promise rules. */
    val llm = FunctionGemma(ModelPaths.file(appContext.filesDir, ModelPaths.LLM), appContext.cacheDir, scope)

    val extraction: ExtractionFeed by lazy {
        ExtractionFeed(
            extractor = Extractor(llm),
            sentences = listen.heard.map { it.text },
            rosterNames = { table.state.value.roster.filter { it.id != identity.deviceId }.map { it.name } },
            scope = scope,
        )
    }

    init {
        table.onSpeaking = { memberId, message, receivedAt ->
            val (start, end) = OverlapRule.toLocal(message.startMs, message.endMs, message.ts, receivedAt)
            peerSpeech.add(PeerSpeech(memberId, start, end, message.rms, message.ownerMatched))
        }
    }

    val filesDir: File get() = appContext.filesDir

    val modelDir: File get() = ModelPaths.root(filesDir)

    val versionName: String = BuildConfig.VERSION_NAME

    val versionCode: Int = BuildConfig.VERSION_CODE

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
