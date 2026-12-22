package com.remsynch.douyinemoji.di

import android.content.Context
import com.remsynch.douyinemoji.data.local.StickerStore
import com.remsynch.douyinemoji.data.local.ExportLogStore
import com.remsynch.douyinemoji.data.preferences.AppPreferences
import com.remsynch.douyinemoji.data.remote.DouyinStickerApi
import com.remsynch.douyinemoji.data.remote.StickerApiParser
import com.remsynch.douyinemoji.data.remote.StickerDownloader
import com.remsynch.douyinemoji.data.repository.AuthRepositoryImpl
import com.remsynch.douyinemoji.data.repository.StickerRepositoryImpl
import com.remsynch.douyinemoji.data.web.DouyinWebSession
import com.remsynch.douyinemoji.domain.repository.AuthRepository
import com.remsynch.douyinemoji.domain.repository.StickerExporter
import com.remsynch.douyinemoji.domain.repository.StickerRepository
import com.remsynch.douyinemoji.media.AnimatedStickerConverter
import com.remsynch.douyinemoji.media.MediaStoreExporter
import com.remsynch.douyinemoji.media.StickerExporterImpl
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Manual dependency graph: small enough to stay explicit, no DI framework
 * overhead, all singletons scoped to the Activity's lifetime (and therefore
 * to its single WebView).
 */
class AppContainer(
    context: Context,
) {
    private val appContext = context.applicationContext
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    val preferences = AppPreferences(appContext)
    val exportLog = ExportLogStore(appContext)
    val webSession = DouyinWebSession(context)
    private val stickerApi = DouyinStickerApi(webSession, StickerApiParser(json))
    val authRepository: AuthRepository = AuthRepositoryImpl(stickerApi)

    val stickerRepository: StickerRepository = StickerRepositoryImpl(
        api = stickerApi,
        downloader = StickerDownloader(
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build(),
        ),
        store = StickerStore(appContext.filesDir, json),
        syncLog = exportLog,
    )

    val stickerExporter: StickerExporter = StickerExporterImpl(
        context = appContext,
        converter = AnimatedStickerConverter(appContext.applicationInfo.nativeLibraryDir),
        mediaStore = MediaStoreExporter(appContext),
        preferences = preferences,
        exportLog = exportLog,
    )

    fun destroy() {
        webSession.destroy()
    }
}
