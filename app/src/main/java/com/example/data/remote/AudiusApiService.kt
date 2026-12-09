package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface AudiusApiService {

    @GET("v1/tracks/trending")
    suspend fun getTrendingTracks(
        @Query("genre") genre: String? = null,
        @Query("time") time: String = "week",
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "SONARA"
    ): AudiusTrackListResponse

    @GET("v1/tracks/search")
    suspend fun searchTracks(
        @Query("query") query: String,
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "SONARA"
    ): AudiusTrackListResponse

    @GET("v1/users/search")
    suspend fun searchUsers(
        @Query("query") query: String,
        @Query("limit") limit: Int = 10,
        @Query("app_name") appName: String = "SONARA"
    ): AudiusUserListResponse

    @GET("v1/users/{userId}")
    suspend fun getUser(
        @Path("userId") userId: String,
        @Query("app_name") appName: String = "SONARA"
    ): AudiusUserResponse

    @GET("v1/users/{userId}/tracks")
    suspend fun getUserTracks(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 15,
        @Query("app_name") appName: String = "SONARA"
    ): AudiusTrackListResponse

    @GET("v1/playlists/trending")
    suspend fun getTrendingPlaylists(
        @Query("time") time: String = "week",
        @Query("limit") limit: Int = 10,
        @Query("app_name") appName: String = "SONARA"
    ): AudiusPlaylistListResponse
}

class AudiusHostManager(
    private val baseOkHttpClient: OkHttpClient? = null
) {

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        (baseOkHttpClient?.newBuilder() ?: OkHttpClient.Builder())
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
            .build()
    }

    private val hostMutex = Mutex()
    private var discoveredHosts: List<String> = emptyList()
    private var activeIndex: Int = 0
    private var cachedApi: Pair<String, AudiusApiService>? = null

    val currentHost: String
        get() = discoveredHosts.getOrNull(activeIndex) ?: DEFAULT_FALLBACK_HOST

    suspend fun getApi(): AudiusApiService = hostMutex.withLock {
        if (discoveredHosts.isEmpty()) {
            discoveredHosts = fetchHealthyHosts()
        }
        val host = currentHost.trimEnd('/') + "/"
        val existing = cachedApi
        if (existing != null && existing.first == host) {
            return existing.second
        }
        val service = createService(host)
        cachedApi = host to service
        return service
    }

    suspend fun rotateHostAndGetApi(): AudiusApiService = hostMutex.withLock {
        if (discoveredHosts.isEmpty()) {
            discoveredHosts = fetchHealthyHosts()
        } else if (discoveredHosts.size > 1) {
            activeIndex = (activeIndex + 1) % discoveredHosts.size
        }
        val host = currentHost.trimEnd('/') + "/"
        val service = createService(host)
        cachedApi = host to service
        return service
    }

    fun buildStreamUrl(trackId: String): String {
        val base = normalizeHttpsStreamUrl(currentHost).trimEnd('/')
        return "$base/v1/tracks/$trackId/stream?app_name=SONARA"
    }

    private fun createService(baseUrl: String): AudiusApiService {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AudiusApiService::class.java)
    }

    private suspend fun fetchHealthyHosts(): List<String> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(BuildConfig.AUDIUS_DISCOVERY_GATEWAY)
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank()) {
                    val adapter = moshi.adapter(AudiusHostDirectoryResponse::class.java)
                    val parsed = adapter.fromJson(body)
                    val valid = parsed?.data
                        ?.map { it.trimEnd('/') }
                        ?.filter { it.startsWith("https://") }
                        .orEmpty()
                    if (valid.isNotEmpty()) return@withContext valid.shuffled().take(5)
                }
            }
        } catch (_: Exception) {
            // Fall through to default discovery gateway
        }
        listOf(DEFAULT_FALLBACK_HOST)
    }

    companion object {
        const val DEFAULT_FALLBACK_HOST = "https://discoveryprovider.audius.co"
    }
}
