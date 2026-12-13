package com.focuslock.app.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.R
import com.focuslock.app.admin.FocusLockAdmin
import com.focuslock.app.lockdown.Store
import kotlinx.coroutines.delay

/**
 * Sends the user to the system Device Admin activation screen. While the
 * admin is active Android blocks uninstall; Focus removes the admin only
 * after the in-app uninstall code has been entered correctly.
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
 * First-open screen: shows the user's personal uninstall code with a Copy
 * button. Shown until the user confirms with Continue; the code stays
 * available later in Settings → Options → Uninstall protection.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val code by Store.uninstallCode.collectAsState()
    var copied by remember { mutableStateOf(false) }
    var adminActive by remember { mutableStateOf(false) }
    var showGate by remember { mutableStateOf(false) }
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
                stringResource(R.string.onboard_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboard_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            // The code itself: big, mono, in a glowing inset box.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        RoundedCornerShape(20.dp)
                    )
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 30.sp,
                    letterSpacing = 4.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(Modifier.height(16.dp))
            NebulaGradientButton(
                text = stringResource(
                    if (copied) R.string.onboard_copied else R.string.onboard_copy
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                clipboard.setText(AnnotatedString(code))
                copied = true
            }
            Spacer(Modifier.height(10.dp))
            NebulaGradientButton(
                text = stringResource(R.string.onboard_continue),
                modifier = Modifier.fillMaxWidth(),
                muted = true,
                onClick = { if (adminActive) onDone() else showGate = true }
            )
            Spacer(Modifier.height(14.dp))
            TextButton(onClick = { requestDeviceAdminProtection(context) }) {
                Text(
                    stringResource(R.string.onboard_protect),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                stringResource(R.string.onboard_protect_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
        }

        if (showGate) {
            AlertDialog(
                onDismissRequest = { showGate = false },
                title = { Text(stringResource(R.string.onboard_gate_title)) },
                text = { Text(stringResource(R.string.onboard_gate_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        showGate = false
                        requestDeviceAdminProtection(context)
                    }) { Text(stringResource(R.string.uninst_protect_btn)) }
                },
                dismissButton = {
                    TextButton(onClick = { showGate = false }) {
                        Text(stringResource(R.string.onboard_gate_later))
                    }
                }
            )
        }
    }
}
