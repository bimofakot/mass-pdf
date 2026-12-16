package com.massbim.masspdf.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.massbim.masspdf.ui.viewmodel.MainViewModel
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel

fun mainViewModelFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(MainViewModel::class.java))
        return MainViewModel(
            appContext = container.appContext,
            pdfRepository = container.pdfRepository,
            prefsRepository = container.prefsRepository,
            thumbnailCache = container.thumbnailCache,
            fileScanner = container.fileScanner,
            intentImporter = container.intentImporter,
            updateManager = container.updateManager,
            dispatchers = container.dispatchers
        ) as T
    }
}

fun readerViewModelFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(ReaderViewModel::class.java))
        return ReaderViewModel(
            appContext = container.appContext,
            renderEngine = container.createRenderEngine(),
            textSearchEngine = container.createTextSearchEngine(),
            pdfRepository = container.pdfRepository,
            prefsRepository = container.prefsRepository,
            dispatchers = container.dispatchers
        ) as T
    }
}
