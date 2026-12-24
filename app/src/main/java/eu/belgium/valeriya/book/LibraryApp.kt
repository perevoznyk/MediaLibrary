package eu.belgium.valeriya.book

import android.app.Application
import android.content.SharedPreferences
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import eu.belgium.valeriya.book.data.AddSeries
import eu.belgium.valeriya.book.data.CoverStore
import eu.belgium.valeriya.book.data.LibraryDatabase
import eu.belgium.valeriya.book.data.LookupService
import eu.belgium.valeriya.book.ui.ThemeSetting
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class LibraryApp : Application(), SingletonImageLoader.Factory {
    val database by lazy {
        Room.databaseBuilder(this, LibraryDatabase::class.java, "library.db").addMigrations(AddSeries).build()
    }

    private val http by lazy {
        OkHttpClient.Builder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", LookupService.USER_AGENT).build())
        }.callTimeout(30, TimeUnit.SECONDS).build()
    }

    val covers by lazy { CoverStore(File(filesDir, "covers"), http) }

    val preferences: SharedPreferences by lazy { getSharedPreferences("settings", MODE_PRIVATE) }

    val theme by lazy { ThemeSetting(preferences) }

    val lookup by lazy { LookupService(http) }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components {
            add(CoverKeyer)
            add(CoverFetcher.Factory(covers))
            // Plain addresses are only used for previews: lookup results and the edit sheet.
            add(OkHttpNetworkFetcherFactory(callFactory = { http }))
        }
        .crossfade(true)
        .build()
}
