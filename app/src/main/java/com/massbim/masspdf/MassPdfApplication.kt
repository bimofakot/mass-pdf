package com.massbim.masspdf

import android.app.Application
import com.massbim.core.common.crash.CrashRecoveryManager
import com.massbim.masspdf.di.AppContainer

class MassPdfApplication : Application() {

    val appContainer: AppContainer by lazy {
        AppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        CrashRecoveryManager.install(
            context = this,
            appName = "MassPDF",
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
        )
    }
}
