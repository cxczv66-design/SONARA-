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

    private val applicationContext = appContext.applicationContext

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val database: SonaraDatabase by lazy { SonaraDatabase.getInstance(applicationContext) }
    val prefsRepo: SonaraPreferencesRepository by lazy { SonaraPreferencesRepository(applicationContext) }
    val hostManager: AudiusHostManager by lazy { AudiusHostManager(okHttpClient) }
    val pipedManager: PipedInstanceManager by lazy { PipedInstanceManager(okHttpClient) }
    val invidiousClient: InvidiousClient by lazy { InvidiousClient(okHttpClient) }
    val innerTubeClient: InnerTubeClient by lazy { InnerTubeClient(okHttpClient) }

    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            context = applicationContext,
            database = database,
            prefsRepo = prefsRepo,
            hostManager = hostManager,
            innerTubeClient = innerTubeClient,
            pipedManager = pipedManager,
            invidiousClient = invidiousClient
        )
    }

    val downloadManager: SonaraDownloadManager by lazy {
        SonaraDownloadManager(
            context = applicationContext,
            database = database,
            musicRepository = musicRepository,
            prefsRepo = prefsRepo
        )
    }

    val appUpdateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            appContext = applicationContext,
            okHttpClient = okHttpClient
        )
    }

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
