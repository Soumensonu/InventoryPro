package com.soumen.inventorypro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.localization.AppLanguage
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.localization.stringsFor
import com.soumen.inventorypro.core.preferences.AppPreferences
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.shell.InventoryAppShell
import com.soumen.inventorypro.core.ui.theme.AppThemeMode
import com.soumen.inventorypro.core.ui.theme.InventoryProTheme
import com.soumen.inventorypro.feature.onboarding.OnboardingScreen
import com.soumen.inventorypro.feature.splash.AnimatedSplashScreen

private enum class LaunchStage { SPLASH, ONBOARDING, MAIN }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val preferences = AppPreferences(applicationContext)
        val appState = ViewModelProvider(
            this,
            AppStateViewModel.Factory(database, preferences)
        )[AppStateViewModel::class.java]

        setContent {
            val isAppReady by appState.isAppReady.collectAsStateWithLifecycle()
            val splashFinished by appState.splashFinished.collectAsStateWithLifecycle()
            val showOnboardingTour by appState.showOnboardingTour.collectAsStateWithLifecycle()
            val config by appState.config.collectAsStateWithLifecycle()

            val themeMode = AppThemeMode.fromName(config.themeModeName)
            val language = AppLanguage.fromCode(config.languageCode)
            val strings = remember(language) { stringsFor(language) }
            val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            val stage = when {
                !splashFinished -> LaunchStage.SPLASH
                !config.hasCompletedOnboarding || showOnboardingTour -> LaunchStage.ONBOARDING
                else -> LaunchStage.MAIN
            }

            Crossfade(
                targetState = stage,
                animationSpec = tween(durationMillis = 360),
                label = "launch_stage_transition"
            ) { currentStage ->
                when (currentStage) {
                    LaunchStage.SPLASH -> AnimatedSplashScreen(
                        isAppReady = isAppReady,
                        onFinished = { appState.markSplashFinished() }
                    )
                    LaunchStage.ONBOARDING -> InventoryProTheme(themeMode = themeMode) {
                        CompositionLocalProvider(
                            LocalAppStrings provides strings,
                            LocalLayoutDirection provides layoutDirection
                        ) {
                            OnboardingScreen(
                                appState = appState,
                                isReplay = config.hasCompletedOnboarding,
                                onFinished = { appState.completeOnboarding() }
                            )
                        }
                    }
                    LaunchStage.MAIN -> InventoryAppShell(appState = appState)
                }
            }
        }
    }
}
