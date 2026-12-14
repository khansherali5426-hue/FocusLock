package com.focuslock.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.R
import com.focuslock.app.service.LockdownService
import kotlinx.coroutines.delay

/**
 * The full App Block panel, opened by the right round button on the front
 * page. Everything app-block related lives here: app picker (with the
 * "select social apps" shortcut), selected-apps list, duration presets +
 * custom H/M/S timer, and the start action.
 */
@Composable
fun AppBlockScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val session by Store.session.collectAsState()
    val blocked by Store.blockedApps.collectAsState()

    BackHandler { onBack() }

    // Shield liveness, re-read on a slow poll (truthful after returning
    // from Accessibility settings).
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val shieldOn = SessionManager.isShieldEnabled(context)
    val shieldAlive = SessionManager.isShieldAlive(context)
    val isOwner = SessionManager.isDeviceOwner(context)

    var timerMs by remember { mutableStateOf(60L * 60_000L) }
    var customTimerOpen by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    var confirmStart by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var installedApps by remember { mutableStateOf<List<AppOption>>(emptyList()) }

    LaunchedEffect(Unit) {
        if (installedApps.isEmpty()) installedApps = loadLaunchableApps(context)
    }
    val labelByPkg = remember(installedApps) {
        installedApps.associate { it.pkg to it.label }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        // ---------------------------------------------------------- header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "←", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color.White
                )
            }
            Spacer(Modifier.height(0.dp))
            Text(
                stringResource(R.string.appblock_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (session != null) {
                // ------------------------------------------- running state
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            if (session?.mode == Mode.FULL)
                                stringResource(R.string.appblock_running_full)
                            else stringResource(R.string.active_block),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFFFA726),
                            letterSpacing = 2.sp
                        )
                        SessionCountdownText()
                        Text(
                            stringResource(R.string.appblock_running_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // -------------------------------------------------- picker
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.appblock_choose_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    stringResource(R.string.appblock_selected_count, blocked.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(onClick = { pickerOpen = true }) { Text(stringResource(R.string.appblock_choose_apps)) }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (blocked.isEmpty()) {
                            Text(
                                stringResource(R.string.appblock_no_apps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            blocked.sorted().forEach { pkg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            labelByPkg[pkg] ?: pkg,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            pkg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = {
                                        Store.saveBlockedApps(blocked - pkg)
                                    }) { Text(stringResource(R.string.action_remove)) }
                                }
                            }
                        }
                    }
                }

                // --------------------------------------------------- timer
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.appblock_hide_for),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            LockdownService.formatDuration(timerMs),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        TimerPresetsRow(
                            selectedMs = timerMs,
                            onSelect = { timerMs = it },
                            onCustom = { customTimerOpen = true }
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.appblock_custom_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // -------------------------------------------------- shield
                if (!shieldOn || !shieldAlive) {
                    Text(
                        if (!shieldOn) stringResource(R.string.appblock_shield_off)
                        else stringResource(R.string.appblock_shield_not_running),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        stringResource(
                            if (isOwner) R.string.appblock_info_do
                            else R.string.appblock_info_no_do
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        // ------------------------------------------------------------ start
        if (session == null) {
            val ready = blocked.isNotEmpty() && shieldOn && shieldAlive
            Button(
                onClick = { confirmStart = true },
                enabled = ready,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text(
                    when {
                        blocked.isEmpty() -> stringResource(R.string.appblock_start_choose)
                        !shieldOn -> stringResource(R.string.appblock_start_shield_on)
                        !shieldAlive -> stringResource(R.string.appblock_start_shield_dead)
                        else -> stringResource(
                            R.string.appblock_start_fmt,
                            LockdownService.formatDuration(timerMs)
                        )
                    },
                    fontSize = 16.sp
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    // ------------------------------------------------------------- dialogs
    if (pickerOpen) {
        AppPickerDialog(
            apps = installedApps,
            selected = blocked,
            onToggle = { pkg ->
                val next = if (pkg in blocked) blocked - pkg else blocked + pkg
                Store.saveBlockedApps(next)
            },
            onQuickSocial = {
                val social = installedApps.filter { it.pkg in SOCIAL_PACKAGES }.map { it.pkg }
                if (social.isEmpty()) {
                    message = context.getString(R.string.err_no_social)
                } else {
                    Store.saveBlockedApps((blocked + social).toSet())
                }
            },
            onClear = { Store.saveBlockedApps(emptySet()) },
            onDismiss = { pickerOpen = false }
        )
    }

    if (customTimerOpen) {
        CustomTimerDialog(
            onDone = { ms ->
                timerMs = ms
                customTimerOpen = false
            },
            onDismiss = { customTimerOpen = false }
        )
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text(stringResource(R.string.appblock_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.appblock_confirm_body,
                        blocked.size,
                        LockdownService.formatDuration(timerMs)
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmStart = false
                    val error = SessionManager.start(
                        context, Mode.APPBLOCK, timerMs,
                        blocked + context.packageName
                    )
                    if (error != null) message = error else onBack()
                }) { Text(stringResource(R.string.dialog_start)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }

    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Focus") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(android.R.string.ok)) } }
        )
    }
}
