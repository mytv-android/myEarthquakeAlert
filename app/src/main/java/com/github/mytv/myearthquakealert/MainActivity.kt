package com.github.mytv.myearthquakealert

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.mytv.myearthquakealert.data.model.LayoutOverride
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.service.DeliveryChecks
import com.github.mytv.myearthquakealert.service.EewMonitorService
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorStatus
import com.github.mytv.myearthquakealert.ui.about.UpdateProgressOverlay
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutKind
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.adaptive.SessionLayout
import com.github.mytv.myearthquakealert.ui.adaptive.isTelevision
import com.github.mytv.myearthquakealert.ui.adaptive.rememberResolvedLayout
import com.github.mytv.myearthquakealert.ui.main.AppShell
import com.github.mytv.myearthquakealert.ui.main.DestinationRequest
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.haptics.AppTouchFeedbackProvider
import com.github.mytv.myearthquakealert.ui.navigation.Destination
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.ui.theme.MyEarthQuakeAlertTheme
import com.github.mytv.myearthquakealert.ui.theme.appColorScheme
import com.github.mytv.myearthquakealert.ui.theme.isDarkFor
import com.github.mytv.myearthquakealert.update.UpdateController
import com.github.mytv.myearthquakealert.wear.WearLinkActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** The destination asked for by the launching intent (诊断 notification action, tiles…). */
    private val destinationRequest = MutableStateFlow<DestinationRequest?>(null)

    private val settingsState = MutableStateFlow<UserSettings?>(null)

    @Volatile
    private var settingsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !settingsReady }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A recreated activity keeps its own navigation state; only a fresh launch applies the extra.
        if (savedInstanceState == null) deliver(intent)
        // 应用内更新: the start-time check (自动检查更新, at most hourly).
        if (savedInstanceState == null) UpdateController.get(this).checkOnStart()

        val app = application as MyEarthQuakeAlertApp
        lifecycleScope.launch {
            try {
                app.settingsRepository.settings
                    .catch { cause ->
                        Log.w("MainActivity", "Unable to read settings; using defaults", cause)
                        emit(UserSettings())
                    }
                    .collect { settings -> acceptSettings(settings) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (cause: Exception) {
                Log.w("MainActivity", "Unable to initialize settings; using defaults", cause)
                acceptSettings(UserSettings())
            }
        }
        setContent {
            val loadedSettings by settingsState.collectAsStateWithLifecycle()
            val settings: UserSettings = loadedSettings ?: return@setContent

            val layout = rememberResolvedLayout(settings.layoutOverride)
            val tenFoot = layout.kind == LayoutKind.TV || layout.kind == LayoutKind.KIOSK
            val dark = tenFoot || isDarkFor(settings.themeMode, isSystemInDarkTheme())
            LaunchedEffect(dark) {
                applyWindowSurface(dark)
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
            }

            val vm: QuakesViewModel = viewModel(factory = QuakesViewModel.Factory)
            val request by destinationRequest.collectAsStateWithLifecycle()
            LifecycleResumeEffect(Unit) {
                vm.refreshIfStale()
                onPauseOrDispose { }
            }

            MyEarthQuakeAlertTheme(darkTheme = dark, tv = layout.kind == LayoutKind.TV) {
                AppTouchFeedbackProvider(settings.touchFeedbackEnabled) {
                    CompositionLocalProvider(
                        LocalResolvedLayout provides layout,
                        LocalUserSettings provides settings,
                    ) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            AppShell(layout = layout, settings = settings, vm = vm, request = request)
                            if (layout.kind == LayoutKind.TV) UpdateProgressOverlay(Modifier.align(Alignment.BottomEnd))
                        }
                    }
                }
            }
        }
    }

    private fun acceptSettings(settings: UserSettings) {
        settingsState.value = settings
        runCatching { applyWindowSurface(startupDarkTheme(settings)) }
            .onFailure { Log.w("MainActivity", "Unable to apply startup surface", it) }
        settingsReady = true
    }

    private fun startupDarkTheme(settings: UserSettings): Boolean {
        val override = SessionLayout.override.value ?: settings.layoutOverride
        val tenFoot = when (override) {
            LayoutOverride.TV, LayoutOverride.KIOSK -> true
            LayoutOverride.AUTO -> isTelevision(this)
            LayoutOverride.PHONE, LayoutOverride.TABLET -> false
        }
        val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        return tenFoot || isDarkFor(settings.themeMode, systemDark)
    }

    private fun applyWindowSurface(dark: Boolean) {
        val surface = appColorScheme(this, dark).surface.toArgb()
        window.setBackgroundDrawable(ColorDrawable(surface))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deliver(intent)
    }

    override fun onResume() {
        super.onResume()
        // Permissions, battery and DND may have changed in the system settings meanwhile.
        DeliveryChecks.refresh(this)
        UpdateController.get(this).onResumed()
        healMonitoring()
    }

    private fun deliver(intent: Intent?) {
        val openHarness = intent?.getBooleanExtra(WearLinkActivity.EXTRA_OPEN_HARNESS, false) == true
        val destination = Destination.fromRoute(intent?.getStringExtra(Destination.EXTRA))
        if (openHarness) {
            destinationRequest.value = DestinationRequest(
                id = SystemClock.elapsedRealtimeNanos(),
                destination = destination ?: Destination.SETTINGS,
                openHarness = true,
            )
            return
        }
        if (destination == null) return
        // Unique across process restarts, so a saved "already handled" id never matches a new intent.
        val page = intent?.getStringExtra(Destination.EXTRA_PAGE)?.takeIf { destination == Destination.SETTINGS }
        destinationRequest.value = DestinationRequest(SystemClock.elapsedRealtimeNanos(), destination, page)
    }

    /**
     * 后台持续监测 is on but the service is not running (killed with the app, or never started
     * on this boot because 开机自动启动 is off): start it again. Starting is idempotent.
     */
    private fun healMonitoring() {
        val app = application as MyEarthQuakeAlertApp
        lifecycleScope.launch {
            val s = app.settingsRepository.settings.first()
            val now = System.currentTimeMillis()
            if (s.serviceEnabled && !s.isPaused(now) && MonitorStatus.state.value.phase == MonitorPhase.OFF) {
                EewMonitorService.start(this@MainActivity)
            }
        }
    }
}
