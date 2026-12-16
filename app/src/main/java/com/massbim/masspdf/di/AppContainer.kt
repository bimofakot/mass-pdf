package com.massbim.masspdf.di

import android.content.Context
import com.massbim.masspdf.data.files.IntentPdfImporter
import com.massbim.masspdf.data.files.PdfFileScanner
import com.massbim.masspdf.data.local.MassPdfDatabase
import com.massbim.masspdf.data.local.PdfRepository
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.pdf.PdfRenderEngine
import com.massbim.masspdf.pdf.PdfTextSearchEngine
import com.massbim.masspdf.pdf.ThumbnailCacheManager
import com.massbim.masspdf.update.AppUpdateManager

/**
 * Lightweight manual dependency container owned by [com.massbim.masspdf.MassPdfApplication].
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    val dispatchers: DispatcherProvider = DefaultDispatcherProvider()

    val database: MassPdfDatabase by lazy {
        MassPdfDatabase.getInstance(appContext)
    }

    val pdfRepository: PdfRepository by lazy {
        PdfRepository(database.massPdfDao())
    }

    val prefsRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val thumbnailCache: ThumbnailCacheManager by lazy {
        ThumbnailCacheManager(appContext, dispatchers)
    }

    val fileScanner: PdfFileScanner by lazy {
        PdfFileScanner(appContext, dispatchers)
    }

    val intentImporter: IntentPdfImporter by lazy {
        IntentPdfImporter(appContext, dispatchers)
    }

    val updateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            context = appContext,
            prefs = prefsRepository,
            dispatchers = dispatchers
        )
    }

    fun createRenderEngine(): PdfRenderEngine = PdfRenderEngine(appContext, dispatchers)

    fun createTextSearchEngine(): PdfTextSearchEngine = PdfTextSearchEngine(appContext, dispatchers)
}
