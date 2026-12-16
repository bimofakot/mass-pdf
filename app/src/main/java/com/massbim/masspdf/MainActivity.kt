package com.massbim.masspdf

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.massbim.masspdf.data.prefs.AppThemeMode
import com.massbim.masspdf.di.mainViewModelFactory
import com.massbim.masspdf.di.readerViewModelFactory
import com.massbim.masspdf.ui.MassPdfApp
import com.massbim.masspdf.ui.theme.MassPdfTheme
import com.massbim.masspdf.ui.viewmodel.MainViewModel
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel

class MainActivity : ComponentActivity() {

    private val appContainer by lazy {
        (application as MassPdfApplication).appContainer
    }

    private val mainViewModel: MainViewModel by viewModels {
        mainViewModelFactory(appContainer)
    }

    private val readerViewModel: ReaderViewModel by viewModels {
        readerViewModelFactory(appContainer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            mainViewModel.handleIncomingIntent(intent)
        }

        setContent {
            val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
            val isDark = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            MassPdfTheme(themeMode = themeMode) {
                MassPdfApp(
                    mainViewModel = mainViewModel,
                    readerViewModel = readerViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mainViewModel.handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        mainViewModel.onAppResumed()
    }
}
