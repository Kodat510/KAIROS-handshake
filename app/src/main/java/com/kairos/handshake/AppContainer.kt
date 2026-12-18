package com.kairos.handshake

import android.content.Context
import com.kairos.handshake.data.AppDatabase
import java.io.File

/**
 * Manual DI: the app's singletons.
 * M0 holds the database and model folder. Keys, link, pipeline and haptics arrive in later milestones.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val filesDir: File get() = appContext.filesDir

    val modelDir: File get() = ModelPaths.root(filesDir)

    val versionName: String = BuildConfig.VERSION_NAME
}
