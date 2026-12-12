package com.focuslock.app.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.focuslock.app.FocusLockApp
import com.focuslock.app.admin.FocusLockAdmin
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.lockdown.WhitelistEntry
import com.focuslock.app.lockdown.normalizeNumber
import com.focuslock.app.service.LockdownService
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Page(val title: String, val emoji: String, val subtitle: String) {
    MAIN("Settings", "", ""),
    PERMISSIONS("Permissions", "🛡️", "Everything Focus needs to work"),
    NUMBERS("Emergency numbers", "📞", "Who can still call during lockdown"),
    APPS("Apps to block", "📱", "Social apps hidden for the timer"),
    OPTIONS("Options", "⚙️", "Call rules and Device Owner mode"),
    HISTORY("History", "🕘", "Your last lockdown sessions"),
    ABOUT("About", "ℹ️", "How Focus works · privacy")
}

/** Categories page + every sub-page. The front screen only opens this. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var page by remember { mutableStateOf(Page.MAIN) }
    BackHandler(enabled = page != Page.MAIN) { page = Page.MAIN }

    when (page) {
        Page.MAIN -> MainPage(
            onBack = onBack,
            onSelect = { page = it }
        )
        Page.PERMISSIONS -> PermissionsPage(onBack = { page = Page.MAIN })
        Page.NUMBERS -> NumbersPage(onBack = { page = Page.MAIN })
        Page.APPS -> AppsPage(onBack = { page = Page.MAIN })
        Page.OPTIONS -> OptionsPage(onBack = { page = Page.MAIN })
        Page.HISTORY -> HistoryPage(onBack = { page = Page.MAIN })
        Page.ABOUT -> AboutPage(onBack = { page = Page.MAIN })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Same nebula starfield as the front page, behind every settings page.
        NebulaBackground(Modifier.fillMaxSize())
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF6D28D9),
                                    Color(0xFF7C3AED),
                                    Color(0xFFC026D3)
                                )
                            )
                        )
                ) {
                    TopAppBar(
                        title = {
                            Text(title, style = MaterialTheme.typography.titleLarge)
                        },
                        navigationIcon = {
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(40.dp)
                                    .shadow(6.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                    .clickable { onBack() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "←",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = Color.White,
                            navigationIconContentColor = Color.White
                        )
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

// =============================================================== main list

@Composable
private fun MainPage(onBack: () -> Unit, onSelect: (Page) -> Unit) {
    val context = LocalContext.current
    val whitelist by Store.whitelist.collectAsState()
    val blocked by Store.blockedApps.collectAsState()
    val history by Store.history.collectAsState()

    val enabledPerms = countEnabledPermissions(context)

    PageScaffold("Settings", onBack) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                emoji = "🛡️",
                title = "Permissions",
                subtitle = "$enabledPerms/7 on",
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.PERMISSIONS) }
            CategoryRow(
                emoji = "📞",
                title = "Numbers",
                subtitle = "${whitelist.size}/10 saved",
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.NUMBERS) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                emoji = "📱",
                title = "App block",
                subtitle = "${blocked.size} selected",
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.APPS) }
            CategoryRow(
                emoji = "⚙️",
                title = "Options",
                subtitle = "Calls · Device Owner",
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.OPTIONS) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                emoji = "🕘",
                title = "History",
                subtitle = "${history.size} sessions",
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.HISTORY) }
            CategoryRow(
                emoji = "ℹ️",
                title = "About",
                subtitle = "How it works",
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.ABOUT) }
        }
    }
}

@Composable
private fun CategoryRow(
    emoji: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Each category gets its own nebula orb colour (violet/cyan/magenta/…).
    val orb = when (emoji) {
        "🛡️" -> Color(0xFF8B5CF6) to Color(0xFF4C1D95)
        "📞" -> Color(0xFF38BDF8) to Color(0xFF075985)
        "📱" -> Color(0xFFE879F9) to Color(0xFF86198F)
        "⚙️" -> Color(0xFF818CF8) to Color(0xFF3730A3)
        "🕘" -> Color(0xFF2DD4BF) to Color(0xFF115E59)
        else -> Color(0xFFF472B6) to Color(0xFF9D174D)
    }
    Box(
        modifier = modifier
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = orb.second.copy(alpha = 0.55f),
                spotColor = orb.second.copy(alpha = 0.55f)
            )
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF2E1B5C), Color(0xFF170D2B))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .padding(16.dp)
    ) {
        Column {
            // 3D orb behind the emoji: radial sphere shading + gloss.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(orb.first, orb.second))),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, style = MaterialTheme.typography.headlineSmall)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .fillMaxWidth(0.6f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.38f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "›",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun countEnabledPermissions(context: Context): Int {
    var n = 0
    if (ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    ) n++
    if (SessionManager.isShieldEnabled(context)) n++
    if (ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    ) n++
    if (!SessionManager.isCallScreeningAvailable(context) ||
        SessionManager.isCallScreeningHeld(context)
    ) n++
    val listeners = Settings.Secure.getString(
        context.contentResolver, "enabled_notification_listeners"
    ) ?: ""
    if (listeners.contains(context.packageName)) n++
    if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    ) n++
    val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    if (pm.isIgnoringBatteryOptimizations(context.packageName)) n++
    return n
}

// ============================================================ permissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionsPage(onBack: () -> Unit) {
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }

    val contactsOk = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    val shieldOk = SessionManager.isShieldEnabled(context)
    val phoneStateOk = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_PHONE_STATE
    ) == PackageManager.PERMISSION_GRANTED
    val screeningAvailable = SessionManager.isCallScreeningAvailable(context)
    val screeningOk = !screeningAvailable || SessionManager.isCallScreeningHeld(context)
    val listeners = Settings.Secure.getString(
        context.contentResolver, "enabled_notification_listeners"
    ) ?: ""
    val listenerOk = listeners.contains(context.packageName)
    val notifOk = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    val batteryOk = powerManager.isIgnoringBatteryOptimizations(context.packageName)

    @Suppress("UNUSED_EXPRESSION") tick

    PageScaffold("Permissions", onBack) {
        Text(
            "Focus needs these to lock the phone, filter calls and hide apps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        PermissionRow("Emergency contacts", contactsOk, "Grant") {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
        PermissionRow("Shield · Accessibility (core)", shieldOk, "Turn on") {
            openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
        PermissionRow("Call detection (answer allowed calls)", phoneStateOk, "Grant") {
            permissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
        }
        PermissionRow("Call screening (block strangers)", screeningOk, "Allow") {
            try {
                val rm = context.getSystemService(android.app.role.RoleManager::class.java)
                if (screeningAvailable && !screeningOk) {
                    roleLauncher.launch(
                        rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING)
                    )
                }
            } catch (_: Exception) {
            }
        }
        PermissionRow("Notification access (mute blocked apps)", listenerOk, "Open") {
            openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        PermissionRow("Show session countdown", notifOk, "Allow") {
            if (Build.VERSION.SDK_INT >= 33) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        }
        PermissionRow("Ignore battery optimization", batteryOk, "Allow") {
            requestBatteryExemption(context)
        }

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text("Diagnostics", style = MaterialTheme.typography.titleMedium)

        val shieldSeen by Store.shieldSeenAt.collectAsState()
        val shieldAlive by Store.shieldAliveNow.collectAsState()
        val lockSeen by Store.lockScreenSeenAt.collectAsState()
        val lastBlockedPkg by Store.lastBlockedPkg.collectAsState()
        val lastBlockedAt by Store.lastBlockedAt.collectAsState()
        val now = System.currentTimeMillis()
        DiagnosticRow(
            "Shield service heartbeat",
            when {
                shieldAlive -> "ALIVE now"
                shieldSeen > 0 && now - shieldSeen < 15_000L -> "alive ${timeLabel(shieldSeen)}"
                shieldSeen > 0 -> "dead since ${timeLabel(shieldSeen)}"
                else -> "never connected"
            }
        )
        DiagnosticRow(
            "Shield setting vs running",
            when {
                shieldAlive -> "enabled and running ✅"
                shieldOk -> "enabled but NOT running — turn it OFF/ON " +
                    "in Accessibility (app updates stop it)"
                else -> "not enabled"
            }
        )
        DiagnosticRow(
            "Lockdown screen last shown",
            if (lockSeen > 0) timeLabel(lockSeen) else "never shown"
        )
        DiagnosticRow(
            "Last blocked app detection",
            if (lastBlockedPkg.isNotEmpty() && lastBlockedAt > 0)
                "$lastBlockedPkg · ${timeLabel(lastBlockedAt)}"
            else "none yet"
        )

        if (!shieldOk || !shieldAlive) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Accessibility settings") }
        }

        val crashLog = remember { FocusLockApp.readLog(context) }
        if (crashLog.isNotBlank()) {
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Error log", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    FocusLockApp.clearLog(context)
                }) { Text("Clear") }
            }
            Text(
                crashLog,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private fun timeLabel(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))

@Composable
private fun PermissionRow(label: String, ok: Boolean, action: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (ok) "✅" else "❌", modifier = Modifier.width(30.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (!ok && action != "n/a") {
            TextButton(onClick = onAction) { Text(action) }
        } else if (ok) {
            Text(
                "on",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ======================================================= emergency numbers

@Composable
private fun NumbersPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val whitelist by Store.whitelist.collectAsState()
    val ready = whitelist.size >= SessionManager.requiredWhitelistSize

    var message by remember { mutableStateOf<String?>(null) }
    var manualAddOpen by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) message = "Contacts permission is needed to pick a number."
    }
    val contactLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val entry = readContact(context, uri)
            if (entry == null) message = "Could not read a phone number from that contact."
            else addWhitelistEntry(entry) { message = it }
        }
    }

    PageScaffold("Emergency numbers", onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Whitelist", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${whitelist.size}/${SessionManager.requiredWhitelistSize}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (ready) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    if (ready) "These numbers can still call during a full lockdown."
                    else "Add at least ${SessionManager.requiredWhitelistSize} numbers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (whitelist.isEmpty()) {
                    Text(
                        "No numbers yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                whitelist.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                entry.number,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            Store.saveWhitelist(whitelist.filterNot { it == entry })
                        }) { Text("Remove") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (ContextCompat.checkSelfPermission(
                                context, Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                        ) contactLauncher.launch(null)
                        else permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }) { Text("Add contact") }
                    OutlinedButton(onClick = { manualAddOpen = true }) { Text("Add manually") }
                }
            }
        }
        Text(
            "Maximum 10. Numbers are compared on their last 10 digits, so " +
                "+91 and 0 prefixes both match.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Focus") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }
        )
    }

    if (manualAddOpen) {
        ManualAddDialog(
            existing = whitelist.mapNotNull { normalizeNumber(it.number) },
            onDone = { entry ->
                addWhitelistEntry(entry) { message = it }
                manualAddOpen = false
            },
            onDismiss = { manualAddOpen = false }
        )
    }
}

// ============================================================= app block

@Composable
private fun AppsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val session by Store.session.collectAsState()
    val blocked by Store.blockedApps.collectAsState()
    val shieldOn = SessionManager.isShieldEnabled(context)
    val isOwner = SessionManager.isDeviceOwner(context)

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick

    var blockTimerMs by remember { mutableStateOf(60L * 60_000L) }
    var customTimerOpen by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<AppOption>>(emptyList()) }
    var pickerOpen by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (installedApps.isEmpty()) installedApps = loadLaunchableApps(context)
    }

    PageScaffold("Apps to block", onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("App block mode", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Selected apps — and Focus itself — stay blocked for the timer. " +
                        "Opening one bounces straight back home behind a cover screen; " +
                        "its notifications are muted." +
                        if (isOwner) " Icons are fully hidden (Device Owner)."
                        else " Icons stay visible in the drawer (Android rule) — " +
                            "full hiding needs Device Owner mode (Options).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${blocked.size} apps", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { pickerOpen = true }) { Text("Choose apps") }
                }
                TimerPresetsRow(
                    selectedMs = blockTimerMs,
                    onSelect = { blockTimerMs = it },
                    onCustom = { customTimerOpen = true }
                )
                Spacer(Modifier.height(8.dp))
                val ready = blocked.isNotEmpty() && shieldOn && session == null
                Button(
                    onClick = { confirmBlock = true },
                    enabled = ready,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            session != null -> "Session running"
                            blocked.isEmpty() -> "Choose apps first"
                            !shieldOn -> "Turn on Shield first (Permissions)"
                            else -> "Start app block"
                        }
                    )
                }
            }
        }

        if (blocked.isNotEmpty()) {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text("Selected", style = MaterialTheme.typography.titleMedium)
                    blocked.forEach { pkg ->
                        Text(
                            "· $pkg",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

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
                if (social.isEmpty()) message = "No known social apps found on this phone."
                else Store.saveBlockedApps((blocked + social).toSet())
            },
            onClear = { Store.saveBlockedApps(emptySet()) },
            onDismiss = { pickerOpen = false }
        )
    }

    if (customTimerOpen) {
        CustomTimerDialog(
            onDone = { ms ->
                blockTimerMs = ms
                customTimerOpen = false
            },
            onDismiss = { customTimerOpen = false }
        )
    }

    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text("Start app block?") },
            text = {
                Text(
                    "${blocked.size} apps + Focus hidden for " +
                        "${LockdownService.formatDuration(blockTimerMs)}."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmBlock = false
                    SessionManager.start(
                        context, Mode.APPBLOCK, blockTimerMs, blocked + context.packageName
                    )?.let { message = it }
                }) { Text("Start") }
            },
            dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("Cancel") } }
        )
    }

    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Focus") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }
        )
    }
}

// ============================================================== options

@Composable
private fun OptionsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val blockOutgoing by Store.blockOutgoing.collectAsState()
    val isOwner = SessionManager.isDeviceOwner(context)

    PageScaffold("Options", onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Block outgoing calls to non-whitelist numbers",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "During a session (full lockdown already makes the " +
                                "dialer unreachable)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = blockOutgoing,
                        onCheckedChange = { Store.saveBlockOutgoing(it) }
                    )
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (isOwner) "Device Owner mode: ON" else "Device Owner mode: OFF",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    if (isOwner) {
                        "True kiosk: blocked apps are physically hidden and Focus " +
                            "cannot be uninstalled during a session."
                    } else {
                        "Standard mode: blocked apps auto-close when opened. To also " +
                            "remove their icons and block uninstall, run this once on a " +
                            "computer with the phone connected:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isOwner) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "adb shell dpm set-device-owner com.focuslock.app/.admin.FocusLockAdmin",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

// ============================================================== history

@Composable
private fun HistoryPage(onBack: () -> Unit) {
    val history by Store.history.collectAsState()

    PageScaffold("History", onBack) {
        if (history.isEmpty()) {
            Text(
                "No sessions yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        history.forEach { h ->
            Card {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        if (h.mode == "FULL") "Full lockdown" else "App block",
                        style = MaterialTheme.typography.titleSmall
                    )
                    val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                    Text(
                        "wanted ${LockdownService.formatDuration(h.durationMs)} · " +
                            "held ${LockdownService.formatDuration(h.heldMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        fmt.format(Date(h.endedAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ================================================================ about

@Composable
private fun AboutPage(onBack: () -> Unit) {
    PageScaffold("About", onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("How Focus works", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. Full lockdown — one round button locks the whole phone for the " +
                        "chosen timer: touch, keys and apps are dead. Only your emergency " +
                        "numbers can call in. There is no stop button.\n\n" +
                        "2. App block — chosen social apps (and Focus itself) are " +
                        "hidden for the timer and their notifications are muted.\n\n" +
                        "3. When the timer ends everything unlocks by itself, even after " +
                        "a reboot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("Privacy", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Everything stays on this phone. Focus has no internet " +
                        "permission, no analytics and no accounts. The shield service " +
                        "never reads what is on your screen — it only watches which app " +
                        "is in front.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            "Focus 1.8 · com.focuslock.app",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// =============================================================== shared

internal data class AppOption(val label: String, val pkg: String)

/** Packages the "Select social apps" shortcut looks for. */
internal val SOCIAL_PACKAGES = setOf(
    "com.instagram.android",
    "com.facebook.katana",
    "com.facebook.lite",
    "com.google.android.youtube",
    "com.zhiliaoapp.musically",
    "com.twitter.android",
    "com.reddit.frontpage",
    "com.snapchat.android",
    "com.whatsapp",
    "com.instagram.barcelona",
    "com.linkedin.android",
    "com.pinterest",
    "com.google.android.apps.youtube.music"
)


@Composable
private fun ManualAddDialog(
    existing: List<String>,
    onDone: (WhitelistEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add number manually") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name (optional)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it.filter { c -> c.isDigit() || c == '+' }.take(16) },
                    label = { Text("Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val normalized = normalizeNumber(number)
                when {
                    normalized == null || normalized.length < 6 ->
                        error = "Enter a valid number (at least 6 digits)."
                    normalized in existing ->
                        error = "That number is already in the list."
                    else -> onDone(
                        WhitelistEntry(
                            name = name.trim().ifEmpty { "Number ${existing.size + 1}" },
                            number = number.trim()
                        )
                    )
                }
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun AppPickerDialog(
    apps: List<AppOption>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onQuickSocial: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.label.contains(query, true) || it.pkg.contains(query, true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose apps to block") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onQuickSocial) { Text("Select social apps") }
                    TextButton(onClick = onClear) { Text("Clear") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    filtered.forEach { app ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = app.pkg in selected,
                                onCheckedChange = { onToggle(app.pkg) }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    app.pkg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            "No apps match.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

internal fun loadLaunchableApps(context: Context): List<AppOption> {
    return try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(intent, 0)
            .map {
                AppOption(
                    label = it.loadLabel(context.packageManager).toString(),
                    pkg = it.activityInfo.packageName
                )
            }
            .distinctBy { it.pkg }
            .filter { it.pkg != context.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun addWhitelistEntry(entry: WhitelistEntry, onError: (String) -> Unit) {
    val normalized = normalizeNumber(entry.number)
    if (normalized == null || normalized.length < 6) {
        onError("That contact has no usable phone number.")
        return
    }
    val current = Store.whitelist.value
    if (current.size >= 10) {
        onError("Maximum 10 emergency numbers.")
        return
    }
    if (current.any { normalizeNumber(it.number) == normalized }) {
        onError("That number is already in the list.")
        return
    }
    Store.saveWhitelist(current + entry)
}

private fun readContact(context: Context, contactUri: Uri): WhitelistEntry? {
    return try {
        val id = contactUri.lastPathSegment ?: return null
        var name = "Unknown"
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
            "${ContactsContract.Contacts._ID}=?",
            arrayOf(id),
            null
        )?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: "Unknown"
        }

        var number: String? = null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
            arrayOf(id),
            "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC"
        )?.use { c ->
            if (c.moveToFirst()) number = c.getString(0)
        }

        number?.let { WhitelistEntry(name = name, number = it) }
    } catch (_: Exception) {
        null
    }
}

private fun openSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action))
    } catch (_: Exception) {
    }
}

private fun openAppNotificationSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    } catch (_: Exception) {
        openSettings(context, Settings.ACTION_SETTINGS)
    }
}

private fun requestBatteryExemption(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
        )
    } catch (_: Exception) {
        openSettings(context, "android.settings.IGNORE_BATTERY_OPTIMIZATIONS_SETTINGS")
    }
}
