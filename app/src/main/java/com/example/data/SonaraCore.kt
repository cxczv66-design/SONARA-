package com.example.data

import android.content.Context
import com.example.data.download.SonaraDownloadManager
import com.example.data.local.SonaraDatabase
import com.example.data.remote.AudiusHostManager
import com.example.data.remote.InnerTubeClient
import com.example.data.remote.InvidiousClient
import com.example.data.remote.PipedInstanceManager
import com.example.data.repository.MusicRepository
import com.example.updater.AppUpdateManager
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class SonaraCore private constructor(appContext: Context) {

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val database: SonaraDatabase = SonaraDatabase.getInstance(appContext)
    val prefsRepo: SonaraPreferencesRepository = SonaraPreferencesRepository(appContext)
    val hostManager: AudiusHostManager = AudiusHostManager()
    val pipedManager: PipedInstanceManager = PipedInstanceManager(okHttpClient)
    val invidiousClient: InvidiousClient = InvidiousClient(okHttpClient)
    val innerTubeClient: InnerTubeClient = InnerTubeClient(okHttpClient)

    val musicRepository: MusicRepository = MusicRepository(
        context = appContext,
        database = database,
        prefsRepo = prefsRepo,
        hostManager = hostManager,
        innerTubeClient = innerTubeClient,
        pipedManager = pipedManager,
        invidiousClient = invidiousClient
    )

    val downloadManager: SonaraDownloadManager = SonaraDownloadManager(
        context = appContext,
        database = database,
        musicRepository = musicRepository,
        prefsRepo = prefsRepo
    )

    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        appContext = appContext,
        okHttpClient = okHttpClient
    )

    companion object {
        @Volatile
        private var INSTANCE: SonaraCore? = null

        fun getInstance(context: Context): SonaraCore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SonaraCore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
