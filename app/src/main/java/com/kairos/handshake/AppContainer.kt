package com.kairos.handshake

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.kairos.handshake.data.AppDatabase
import com.kairos.handshake.data.Contact
import com.kairos.handshake.identity.IdentityStore
import com.kairos.handshake.link.NearbyLink
import com.kairos.handshake.link.RosterMember
import com.kairos.handshake.link.TableSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Manual DI: the app's singletons. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val identity = IdentityStore(appContext)

    private val nearby = NearbyLink(appContext)

    val table = TableSession(
        link = nearby,
        signer = identity,
        identity = identity::local,
        schedule = { delayMs, action -> mainHandler.postDelayed(action, delayMs) },
        onRoster = ::saveContacts,
    ).also { nearby.events = it }

    val filesDir: File get() = appContext.filesDir

    val modelDir: File get() = ModelPaths.root(filesDir)

    val versionName: String = BuildConfig.VERSION_NAME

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
