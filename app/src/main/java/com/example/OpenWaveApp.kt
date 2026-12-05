package com.example

import android.app.Application
import androidx.room.Room
import com.example.data.download.AudioDownloadManager
import com.example.data.local.OpenWaveDatabase
import com.example.data.remote.ArchiveApi
import com.example.data.remote.ArchiveJsonAdapters
import com.example.data.remote.ItunesPodcastApi
import com.example.data.remote.RssFeedParser
import com.example.data.repository.OpenWaveRepository
import com.example.player.PlayerController
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .add(ArchiveJsonAdapters())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val archiveApi: ArchiveApi = Retrofit.Builder()
        .baseUrl("https://archive.org/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(ArchiveApi::class.java)

    private val itunesPodcastApi: ItunesPodcastApi = Retrofit.Builder()
        .baseUrl("https://itunes.apple.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(ItunesPodcastApi::class.java)

    private val rssFeedParser = RssFeedParser(okHttpClient)

    private val database: OpenWaveDatabase = Room.databaseBuilder(
        application,
        OpenWaveDatabase::class.java,
        "openwave_db"
    ).build()

    private val downloadManager = AudioDownloadManager(
        context = application,
        okHttpClient = okHttpClient,
        dao = database.openWaveDao()
    )

    val repository = OpenWaveRepository(
        archiveApi = archiveApi,
        itunesPodcastApi = itunesPodcastApi,
        rssFeedParser = rssFeedParser,
        dao = database.openWaveDao(),
        downloadManager = downloadManager
    )

    val playerController = PlayerController(
        context = application,
        repository = repository
    )
}

class OpenWaveApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
