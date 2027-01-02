package com.pooks.app.di

import android.content.Context
import com.pooks.app.data.local.PooksDatabase
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.remote.NetworkModule
import com.pooks.app.data.remote.StandardEbooksClient
import com.pooks.app.data.repository.AuthRepository
import com.pooks.app.data.repository.DiscoveryRepository
import com.pooks.app.data.repository.DownloadRepository
import com.pooks.app.data.repository.GutenbergCatalogRepository
import com.pooks.app.data.repository.ImportManager
import com.pooks.app.data.repository.LibraryRepository
import com.pooks.app.data.repository.SyncRepository
import com.pooks.app.reader.ReadiumEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = PooksDatabase.getInstance(appContext)
    val settingsDataStore = SettingsDataStore(appContext)

    val moshi = NetworkModule.createMoshi()
    val okHttpClient = NetworkModule.createOkHttpClient(appContext)
    val downloadOkHttpClient = NetworkModule.createDownloadOkHttpClient(okHttpClient)

    val gutendexApi = NetworkModule.createGutendexApi(okHttpClient, moshi)
    val openLibraryApi = NetworkModule.createOpenLibraryApi(okHttpClient, moshi)
    val wikisourceApi = NetworkModule.createWikisourceApi(okHttpClient, moshi)
    val internetArchiveApi = NetworkModule.createInternetArchiveApi(okHttpClient, moshi)
    val standardEbooksClient = StandardEbooksClient(okHttpClient)

    val readiumEngine = ReadiumEngine(appContext)

    val libraryRepository = LibraryRepository(
        bookDao = database.bookDao(),
        annotationDao = database.annotationDao()
    )

    val gutenbergCatalogRepository = GutenbergCatalogRepository(
        gutendexApi = gutendexApi
    )

    val discoveryRepository = DiscoveryRepository(
        openLibraryApi = openLibraryApi,
        wikisourceApi = wikisourceApi,
        internetArchiveApi = internetArchiveApi,
        standardEbooksClient = standardEbooksClient,
        gutenbergRepository = gutenbergCatalogRepository,
        cacheDao = database.cacheDao(),
        libraryRepository = libraryRepository,
        moshi = moshi
    )

    val downloadRepository = DownloadRepository(
        context = appContext,
        bookDao = database.bookDao(),
        settingsDataStore = settingsDataStore
    )

    val importManager = ImportManager(
        context = appContext,
        readiumEngine = readiumEngine,
        libraryRepository = libraryRepository
    )

    val authRepository = AuthRepository(appContext)
    val syncRepository = SyncRepository(appContext, libraryRepository)
}
