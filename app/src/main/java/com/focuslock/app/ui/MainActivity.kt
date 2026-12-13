package com.focuslock.app.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import kotlinx.coroutines.delay

/**
 * Two screens only: the front page (timer + round button) and Settings.
 * On entry it also does one hygiene pass: a session whose time ran out while
 * the process was dead is released immediately so the front page never shows
 * a stale "active" state.
 */
internal fun isProtectionOn(context: Context): Boolean = try {
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
        as android.app.admin.DevicePolicyManager
    dpm.isAdminActive(
        android.content.ComponentName(
            context, com.focuslock.app.admin.FocusLockAdmin::class.java
        )
    )
} catch (_: Exception) {
    false
}

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.focuslock.app.lockdown.LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        if (Store.isExpired()) SessionManager.release(this, "startup")

        // No live session: make sure an earlier crash could not leave our
        // launcher icon hidden.
        if (Store.session.value == null) SessionManager.showOwnLauncherIcon(this)

        // Self-hide: during an app block FocusLock itself is a blocked app,
        // so opening it by any route goes straight back home.
        if (Store.session.value?.mode == Mode.APPBLOCK) {
            leaveForHome()
            finish()
            return
        }

        setContent {
            MaterialTheme(
                // Nebula theme: deep-space violet/magenta on near-black indigo.
                colorScheme = darkColorScheme(
                    primary = androidx.compose.ui.graphics.Color(0xFF8B5CF6),
                    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
                    secondary = androidx.compose.ui.graphics.Color(0xFFE879F9),
                    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
                    tertiary = androidx.compose.ui.graphics.Color(0xFF22D3EE),
                    background = androidx.compose.ui.graphics.Color(0xFF0B0614),
                    onBackground = androidx.compose.ui.graphics.Color(0xFFEDE9FE),
                    surface = androidx.compose.ui.graphics.Color(0xFF170D2B),
                    onSurface = androidx.compose.ui.graphics.Color(0xFFEDE9FE),
                    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF26164A),
                    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB9A8E3),
                    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF120820),
                    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF1D1038),
                    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF241447),
                    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF2C1A56),
                    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF372064),
                    error = androidx.compose.ui.graphics.Color(0xFFFF8A80),
                    onError = androidx.compose.ui.graphics.Color(0xFF45000A)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                var inSettings by remember { mutableStateOf(false) }
                BackHandler(enabled = inSettings) { inSettings = false }

                // Self-healing: opening the app while a session runs re-asserts
                // everything (lockdown screen, foreground service, alarm). This
                // covers process death, OEM kills and any missed re-engage.
                LaunchedEffect(Unit) {
                    val session = Store.session.value
                    if (session != null && !Store.isExpired()) {
                        SessionManager.ensureEngaged(applicationContext)
                    }
                }

                var showOnboarding by remember {
                    mutableStateOf(
                        !Store.codeOnboardingDone.value ||
                            !isProtectionOn(this@MainActivity.applicationContext)
                    )
                }
                // If protection gets switched off while the app sits in the
                // background, the code screen comes back within seconds.
                LaunchedEffect(Unit) {
                    while (true) {
                        if (Store.session.value == null &&
                            !isProtectionOn(this@MainActivity.applicationContext)
                        ) {
                            showOnboarding = true
                        }
                        delay(2000)
                    }
                }
                if (showOnboarding) {
                    OnboardingScreen(onDone = {
                        Store.markCodeOnboardingDone()
                        showOnboarding = false
                    })
                } else AnimatedContent(
                    targetState = inSettings,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen"
                ) { settings ->
                    if (settings) {
                        SettingsScreen(onBack = { inSettings = false })
                    } else {
                        HomeScreen(onOpenSettings = { inSettings = true })
                    }
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Store.isExpired()) {
            SessionManager.release(this, "resume-expired")
        } else if (Store.session.value?.mode == Mode.APPBLOCK) {
            // Brought to front while self-blocked (icon tap, recents,
            // notification tap): leave immediately, every time.
            leaveForHome()
            finish()
        }
    }

    private fun leaveForHome() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
