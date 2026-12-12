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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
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
                "  App Block",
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
                            if (session?.mode == Mode.FULL) "FULL LOCKDOWN RUNNING"
                            else "APP BLOCK ACTIVE",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFFFA726),
                            letterSpacing = 2.sp
                        )
                        SessionCountdownText()
                        Text(
                            "Apps stay hidden until the timer ends. " +
                                "No stop button.",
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
                                    "Apps to hide",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "${blocked.size} selected · FocusLock hides itself too",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(onClick = { pickerOpen = true }) { Text("Choose apps") }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (blocked.isEmpty()) {
                            Text(
                                "No apps selected yet. Tap Choose apps — " +
                                    "the picker has a one-tap \"Select social apps\" shortcut.",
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
                                    }) { Text("Remove") }
                                }
                            }
                        }
                    }
                }

                // --------------------------------------------------- timer
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Hide for",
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
                            "Custom allows any duration — hours, minutes, seconds.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // -------------------------------------------------- shield
                if (!shieldOn || !shieldAlive) {
                    Text(
                        if (!shieldOn)
                            "Shield is OFF — turn it on in ⚙ Settings → Permissions."
                        else
                            "Shield is enabled but not running — toggle it OFF/ON " +
                                "in ⚙ Settings → Permissions (updates stop it).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        "Opening a hidden app (or FocusLock itself) bounces " +
                            "straight back home behind a cover screen, and its " +
                            "notifications are muted." +
                            if (isOwner) " Icons are fully hidden (Device Owner)."
                            else " Full icon hiding needs Device Owner mode " +
                                "(⚙ Settings → Options).",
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
                        blocked.isEmpty() -> "Choose apps first"
                        !shieldOn -> "Turn on Shield first"
                        !shieldAlive -> "Shield not running"
                        else -> "Start app block · ${LockdownService.formatDuration(timerMs)}"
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
                    message = "No known social apps found on this phone."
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
            title = { Text("Start app block?") },
            text = {
                Text(
                    "${blocked.size} apps + FocusLock hidden for " +
                        "${LockdownService.formatDuration(timerMs)}. " +
                        "Opening one bounces straight back home. " +
                        "It ends only when the timer ends."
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
                }) { Text("Start") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text("Cancel") }
            }
        )
    }

    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("FocusLock") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }
        )
    }
}
