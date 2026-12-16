package com.massbim.masspdf

import android.app.Application
import com.massbim.masspdf.di.AppContainer

class MassPdfApplication : Application() {

    val appContainer: AppContainer by lazy {
        AppContainer(this)
    }
}
