package com.focuslock.app.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focuslock.app.R
import com.focuslock.app.admin.FocusLockAdmin
import kotlinx.coroutines.delay

/**
 * Sends the user to the system Device Admin activation screen. While the
 * admin is active Android blocks uninstall until it is deactivated in
 * system Settings (always allowed by Android — a friction step, no code).
 */
fun requestDeviceAdminProtection(context: Context) {
    try {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                ComponentName(context, FocusLockAdmin::class.java)
            )
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

/**
 * First-open screen (shown once): explains and offers the optional
 * uninstall protection (device admin). Continue unlocks once protection
 * is ON; the choice is remembered afterwards.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var adminActive by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            adminActive = isProtectionOn(context)
            delay(1000)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NebulaBackground(Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LockGlyph(
                modifier = Modifier.size(76.dp),
                tint = Color.White,
                holeColor = Color(0xFF7C3AED)
            )
            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.onboard_protect),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboard_protect_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            NebulaGradientButton(
                text = stringResource(R.string.onboard_protect),
                modifier = Modifier.fillMaxWidth(),
                enabled = !adminActive
            ) {
                requestDeviceAdminProtection(context)
            }
            Spacer(Modifier.height(10.dp))
            NebulaGradientButton(
                text = stringResource(R.string.onboard_continue),
                modifier = Modifier.fillMaxWidth(),
                muted = true,
                enabled = adminActive,
                onClick = onDone
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
