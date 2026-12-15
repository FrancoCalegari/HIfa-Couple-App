package com.example.hifa.franco.calegari

import android.app.Application
import com.example.hifa.franco.calegari.core.cache.OfflineCacheStore
import com.example.hifa.franco.calegari.core.diagnostics.HifaDiagnosticLog
import com.example.hifa.franco.calegari.core.network.AndroidNetworkMonitor
import com.example.hifa.franco.calegari.core.network.AuthInterceptor
import com.example.hifa.franco.calegari.core.network.ConnectivityObserver
import com.example.hifa.franco.calegari.core.network.HifaApiService
import com.example.hifa.franco.calegari.core.network.UnauthorizedInterceptor
import com.example.hifa.franco.calegari.core.notifications.NotificationHelper
import com.example.hifa.franco.calegari.core.notifications.PartnerNotificationsScheduler
import com.example.hifa.franco.calegari.core.storage.TokenStorage
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncManager
import com.example.hifa.franco.calegari.core.sync.RepositorySyncChunkExecutor
import com.example.hifa.franco.calegari.core.updater.AppUpdateController
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val tokenStorage = TokenStorage(application)
    val unauthorizedInterceptor = UnauthorizedInterceptor()
    val offlineCacheStore = OfflineCacheStore(application)
    val networkMonitor: ConnectivityObserver = AndroidNetworkMonitor(application)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor { tokenStorage.getTokenSync() })
            .addInterceptor(unauthorizedInterceptor)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
        }
        builder.build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    val apiService: HifaApiService by lazy {
        retrofit.create(HifaApiService::class.java)
    }

    val repository: HifaRepository by lazy {
        HifaRepository(
            api = apiService,
            tokenStorage = tokenStorage,
            appContext = application,
            cacheStore = offlineCacheStore,
            connectivityObserver = networkMonitor
        )
    }

    val chunkedSyncManager: ChunkedSyncManager by lazy {
        ChunkedSyncManager(
            connectivityObserver = networkMonitor,
            executor = RepositorySyncChunkExecutor(repository),
            onSyncEvent = { message -> HifaDiagnosticLog.recordInfo("SYNC", message) }
        )
    }

    val appUpdateController: AppUpdateController by lazy {
        AppUpdateController(application, tokenStorage)
    }
}

class HifaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        HifaDiagnosticLog.install(this)
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
        if (!container.tokenStorage.getTokenSync().isNullOrBlank()) {
            PartnerNotificationsScheduler.schedulePeriodic(this)
        }
    }
}
