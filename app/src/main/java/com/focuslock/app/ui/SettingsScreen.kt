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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.focuslock.app.FocusLockApp
import com.focuslock.app.R
import com.focuslock.app.admin.FocusLockAdmin
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.lockdown.WhitelistEntry
import com.focuslock.app.lockdown.normalizeNumber
import com.focuslock.app.service.LockdownService
import com.focuslock.app.service.RescueVoiceService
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
    ABOUT("About", "ℹ️", "How Focus works · privacy"),
    LANGUAGE("Language", "🌐", "")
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
        Page.LANGUAGE -> LanguagePage(onBack = { page = Page.MAIN })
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
                        .statusBarsPadding()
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
                                    .padding(start = 10.dp)
                                    .size(44.dp)
                                    .shadow(
                                        elevation = 10.dp,
                                        shape = CircleShape,
                                        ambientColor = Color(0xFFC026D3).copy(alpha = 0.55f),
                                        spotColor = Color(0xFFC026D3).copy(alpha = 0.55f)
                                    )
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                    )
                                    .border(
                                        1.5.dp,
                                        Color.White.copy(alpha = 0.5f),
                                        CircleShape
                                    )
                                    .clickable { onBack() },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 5.dp)
                                        .fillMaxWidth(0.6f)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.4f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                                Text(
                                    "←",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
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
    val uiLanguage by Store.uiLanguage.collectAsState()
    val currentLangLabel = when (uiLanguage) {
        "hinglish" -> "Hinglish"
        "hi" -> "हिन्दी"
        "es" -> "Español"
        "fr" -> "Français"
        "de" -> "Deutsch"
        "ar" -> "العربية"
        "en" -> "English"
        else -> stringResource(R.string.language_system)
    }

    PageScaffold(stringResource(R.string.settings_title), onBack) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                glyph = SettingsGlyph.SHIELD,
                title = stringResource(R.string.cat_permissions),
                subtitle = stringResource(R.string.cat_permissions_count, enabledPerms),
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.PERMISSIONS) }
            CategoryRow(
                glyph = SettingsGlyph.PHONE,
                title = stringResource(R.string.cat_numbers),
                subtitle = stringResource(R.string.cat_numbers_count, whitelist.size),
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.NUMBERS) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                glyph = SettingsGlyph.APPS,
                title = stringResource(R.string.cat_appblock),
                subtitle = stringResource(R.string.cat_appblock_count, blocked.size),
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.APPS) }
            CategoryRow(
                glyph = SettingsGlyph.GEAR,
                title = stringResource(R.string.cat_options),
                subtitle = stringResource(R.string.cat_options_sub),
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.OPTIONS) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                glyph = SettingsGlyph.CLOCK,
                title = stringResource(R.string.cat_history),
                subtitle = stringResource(R.string.cat_history_count, history.size),
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.HISTORY) }
            CategoryRow(
                glyph = SettingsGlyph.INFO,
                title = stringResource(R.string.cat_about),
                subtitle = stringResource(R.string.cat_about_sub),
                modifier = Modifier.weight(1f)
            ) { onSelect(Page.ABOUT) }
        }
        CategoryRow(
            glyph = SettingsGlyph.GLOBE,
            title = stringResource(R.string.cat_language),
            subtitle = currentLangLabel,
            modifier = Modifier.fillMaxWidth()
        ) { onSelect(Page.LANGUAGE) }
    }
}

private enum class SettingsGlyph { SHIELD, PHONE, APPS, GEAR, CLOCK, INFO, GLOBE }

/** Hand-drawn white glyphs for the settings orbs (48-unit grid, scaled). */
@Composable
private fun SettingsGlyphIcon(kind: SettingsGlyph, modifier: Modifier, dark: Color) {
    Canvas(modifier) {
        val u = size.width / 48f
        fun x(v: Float) = v * u
        fun y(v: Float) = v * u
        val white = Color.White
        when (kind) {
            SettingsGlyph.SHIELD -> {
                val shield = Path().apply {
                    moveTo(x(24f), y(5f))
                    lineTo(x(39f), y(10f))
                    lineTo(x(39f), y(23f))
                    cubicTo(x(39f), y(34f), x(32f), y(41f), x(24f), y(44f))
                    cubicTo(x(16f), y(41f), x(9f), y(34f), x(9f), y(23f))
                    lineTo(x(9f), y(10f))
                    close()
                }
                drawPath(shield, white)
                drawPath(
                    Path().apply {
                        moveTo(x(17f), y(24f))
                        lineTo(x(22f), y(29f))
                        lineTo(x(32f), y(18f))
                    },
                    dark,
                    style = Stroke(width = 3.5f * u, cap = StrokeCap.Round)
                )
            }
            SettingsGlyph.PHONE -> {
                drawRoundRect(
                    white,
                    topLeft = Offset(x(16f), y(6f)),
                    size = Size(x(16f), y(36f)),
                    cornerRadius = CornerRadius(x(4f), x(4f))
                )
                drawLine(
                    dark, Offset(x(21f), y(11f)), Offset(x(27f), y(11f)),
                    strokeWidth = 2.5f * u, cap = StrokeCap.Round
                )
                drawCircle(dark, radius = x(1.8f), center = Offset(x(24f), y(37f)))
            }
            SettingsGlyph.APPS -> {
                val cell = x(13f)
                val spots = listOf(
                    Offset(x(9f), y(9f)), Offset(x(26f), y(9f)),
                    Offset(x(9f), y(26f)), Offset(x(26f), y(26f))
                )
                spots.forEach { p ->
                    drawRoundRect(
                        white,
                        topLeft = p,
                        size = Size(cell, cell),
                        cornerRadius = CornerRadius(x(4f), x(4f))
                    )
                }
            }
            SettingsGlyph.GEAR -> {
                for (i in 0 until 8) {
                    val angle = i * 45f
                    withTransform({
                        rotate(angle, Offset(x(24f), y(24f)))
                    }) {
                        drawRoundRect(
                            white,
                            topLeft = Offset(x(21f), y(4f)),
                            size = Size(x(6f), y(10f)),
                            cornerRadius = CornerRadius(x(2f), x(2f))
                        )
                    }
                }
                drawCircle(white, radius = x(9f), center = Offset(x(24f), y(24f)))
                drawCircle(dark, radius = x(3.2f), center = Offset(x(24f), y(24f)))
            }
            SettingsGlyph.CLOCK -> {
                drawCircle(
                    white, radius = x(19f), center = Offset(x(24f), y(24f)),
                    style = Stroke(width = 3.5f * u)
                )
                drawLine(
                    white, Offset(x(24f), y(24f)), Offset(x(24f), y(13f)),
                    strokeWidth = 3.5f * u, cap = StrokeCap.Round
                )
                drawLine(
                    white, Offset(x(24f), y(24f)), Offset(x(31f), y(28f)),
                    strokeWidth = 3.5f * u, cap = StrokeCap.Round
                )
            }
            SettingsGlyph.INFO -> {
                drawCircle(white, radius = x(19f), center = Offset(x(24f), y(24f)))
                drawCircle(dark, radius = x(2.6f), center = Offset(x(24f), y(16f)))
                drawRoundRect(
                    dark,
                    topLeft = Offset(x(22.2f), y(22f)),
                    size = Size(x(3.6f), y(12f)),
                    cornerRadius = CornerRadius(x(1.8f), x(1.8f))
                )
            }
            SettingsGlyph.GLOBE -> {
                drawCircle(
                    white, radius = x(19f), center = Offset(x(24f), y(24f)),
                    style = Stroke(width = 3f * u)
                )
                drawOval(
                    white,
                    topLeft = Offset(x(15f), y(5f)),
                    size = Size(x(18f), y(38f)),
                    style = Stroke(width = 2.5f * u)
                )
                drawLine(
                    white, Offset(x(5f), y(24f)), Offset(x(43f), y(24f)),
                    strokeWidth = 2.5f * u
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    glyph: SettingsGlyph,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Each category gets its own nebula orb colour (violet/cyan/magenta/…).
    val orb = when (glyph) {
        SettingsGlyph.SHIELD -> Color(0xFF8B5CF6) to Color(0xFF4C1D95)
        SettingsGlyph.PHONE -> Color(0xFF38BDF8) to Color(0xFF075985)
        SettingsGlyph.APPS -> Color(0xFFE879F9) to Color(0xFF86198F)
        SettingsGlyph.GEAR -> Color(0xFF818CF8) to Color(0xFF3730A3)
        SettingsGlyph.CLOCK -> Color(0xFF2DD4BF) to Color(0xFF115E59)
        SettingsGlyph.INFO -> Color(0xFFF472B6) to Color(0xFF9D174D)
        SettingsGlyph.GLOBE -> Color(0xFFFB7185) to Color(0xFF9F1239)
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
                SettingsGlyphIcon(glyph, Modifier.size(25.dp), orb.second)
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
                    Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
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

    PageScaffold(stringResource(R.string.cat_permissions), onBack) {
        Text(
            stringResource(R.string.perm_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        PermissionRow(stringResource(R.string.perm_contacts), contactsOk, stringResource(R.string.action_grant)) {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
        PermissionRow(stringResource(R.string.perm_shield), shieldOk, stringResource(R.string.action_turn_on)) {
            openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
        PermissionRow(stringResource(R.string.perm_call_detection), phoneStateOk, stringResource(R.string.action_grant)) {
            permissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
        }
        PermissionRow(stringResource(R.string.perm_call_screening), screeningOk, stringResource(R.string.action_allow)) {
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
        PermissionRow(stringResource(R.string.perm_notif_access), listenerOk, stringResource(R.string.action_open)) {
            openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        PermissionRow(stringResource(R.string.perm_notif_countdown), notifOk, stringResource(R.string.action_allow)) {
            if (Build.VERSION.SDK_INT >= 33) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        }
        PermissionRow(stringResource(R.string.perm_battery), batteryOk, stringResource(R.string.action_allow)) {
            requestBatteryExemption(context)
        }

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.titleMedium)

        val shieldSeen by Store.shieldSeenAt.collectAsState()
        val shieldAlive by Store.shieldAliveNow.collectAsState()
        val lockSeen by Store.lockScreenSeenAt.collectAsState()
        val lastBlockedPkg by Store.lastBlockedPkg.collectAsState()
        val lastBlockedAt by Store.lastBlockedAt.collectAsState()
        val now = System.currentTimeMillis()
        DiagnosticRow(
            stringResource(R.string.diag_heartbeat),
            when {
                shieldAlive -> stringResource(R.string.diag_alive_now)
                shieldSeen > 0 && now - shieldSeen < 15_000L ->
                    stringResource(R.string.diag_alive_at, timeLabel(shieldSeen))
                shieldSeen > 0 ->
                    stringResource(R.string.diag_dead_since, timeLabel(shieldSeen))
                else -> stringResource(R.string.diag_never)
            }
        )
        DiagnosticRow(
            stringResource(R.string.diag_setting_vs_running),
            when {
                shieldAlive -> stringResource(R.string.diag_enabled_running)
                shieldOk -> stringResource(R.string.diag_enabled_not_running)
                else -> stringResource(R.string.diag_not_enabled)
            }
        )
        DiagnosticRow(
            stringResource(R.string.diag_lock_shown),
            if (lockSeen > 0) timeLabel(lockSeen)
            else stringResource(R.string.diag_never_shown)
        )
        DiagnosticRow(
            stringResource(R.string.diag_last_blocked),
            if (lastBlockedPkg.isNotEmpty() && lastBlockedAt > 0)
                stringResource(
                    R.string.diag_last_blocked_value,
                    lastBlockedPkg, timeLabel(lastBlockedAt)
                )
            else stringResource(R.string.diag_none_yet)
        )

        if (!shieldOk || !shieldAlive) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.perm_open_accessibility)) }
        }

        val crashLog = remember { FocusLockApp.readLog(context) }
        if (crashLog.isNotBlank()) {
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.diag_error_log), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    FocusLockApp.clearLog(context)
                }) { Text(stringResource(R.string.diag_clear)) }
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
                stringResource(R.string.state_on),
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
        if (!granted) message = context.getString(R.string.err_contacts_permission)
    }
    val contactLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val entry = readContact(context, uri)
            if (entry == null) message = context.getString(R.string.err_contact_read)
            else addWhitelistEntry(context, entry) { message = it }
        }
    }

    PageScaffold(stringResource(R.string.numbers_title), onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.numbers_whitelist), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(
                            R.string.numbers_count_fmt,
                            whitelist.size, SessionManager.requiredWhitelistSize
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (ready) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    if (ready) stringResource(R.string.numbers_ready_note)
                    else stringResource(
                        R.string.numbers_need_note,
                        SessionManager.requiredWhitelistSize
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (whitelist.isEmpty()) {
                    Text(
                        stringResource(R.string.numbers_none),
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
                        }) { Text(stringResource(R.string.action_remove)) }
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
                    }) { Text(stringResource(R.string.numbers_add_contact)) }
                    OutlinedButton(onClick = { manualAddOpen = true }) { Text(stringResource(R.string.numbers_add_manual)) }
                }
            }
        }
        Text(
            stringResource(R.string.numbers_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (manualAddOpen) {
        ManualAddDialog(
            existing = whitelist.mapNotNull { normalizeNumber(it.number) },
            onDone = { entry ->
                addWhitelistEntry(context, entry) { message = it }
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

    PageScaffold(stringResource(R.string.apps_settings_title), onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.apps_mode_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        if (isOwner) R.string.apps_desc_do else R.string.apps_desc_no_do
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.apps_count_fmt, blocked.size), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { pickerOpen = true }) { Text(stringResource(R.string.appblock_choose_apps)) }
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
                            session != null -> stringResource(R.string.apps_button_running)
                            blocked.isEmpty() -> stringResource(R.string.appblock_start_choose)
                            !shieldOn -> stringResource(R.string.apps_button_shield_first)
                            else -> stringResource(R.string.apps_button_start)
                        }
                    )
                }
            }
        }

        if (blocked.isNotEmpty()) {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.apps_selected_title), style = MaterialTheme.typography.titleMedium)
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
                if (social.isEmpty()) message = context.getString(R.string.err_no_social)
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
            title = { Text(stringResource(R.string.appblock_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.appblock_confirm_body,
                        blocked.size,
                        LockdownService.formatDuration(blockTimerMs)
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmBlock = false
                    SessionManager.start(
                        context, Mode.APPBLOCK, blockTimerMs, blocked + context.packageName
                    )?.let { message = it }
                }) { Text(stringResource(R.string.dialog_start)) }
            },
            dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text(stringResource(android.R.string.cancel)) } }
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

// ============================================================== options

@Composable
private fun LanguagePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val current by Store.uiLanguage.collectAsState()

    val options = listOf(
        "system" to stringResource(R.string.language_system),
        "hinglish" to "Hinglish",
        "en" to "English",
        "hi" to "हिन्दी",
        "es" to "Español",
        "fr" to "Français",
        "de" to "Deutsch",
        "ar" to "العربية"
    )

    PageScaffold(stringResource(R.string.language_title), onBack) {
        Text(
            stringResource(R.string.language_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        options.forEach { (code, label) ->
            val selected = current == code
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    .border(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable {
                        if (code != current) {
                            Store.saveLanguage(code)
                            activity?.recreate()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Text(
                        "✓",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val blockOutgoing by Store.blockOutgoing.collectAsState()
    val isOwner = SessionManager.isDeviceOwner(context)

    PageScaffold(stringResource(R.string.options_title), onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.options_outgoing_title),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            stringResource(R.string.options_outgoing_sub),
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
                    stringResource(
                        if (isOwner) R.string.options_do_on_title
                        else R.string.options_do_off_title
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(
                        if (isOwner) R.string.options_do_on_body
                        else R.string.options_do_off_body
                    ),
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

        UninstallProtectionCard()
        AdminRescueCard()
    }
}

/** Big 3D nebula button shared by onboarding + settings (gradient, gloss border, glow). */
@Composable
fun NebulaGradientButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    muted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = when {
        !enabled -> listOf(Color(0xFF504868), Color(0xFF372F4D))
        danger -> listOf(Color(0xFFEC4899), Color(0xFFBE123C))
        muted -> listOf(Color(0xFF372064), Color(0xFF241447))
        else -> listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary
        )
    }
    Box(
        modifier = modifier
            .height(52.dp)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(50),
                ambientColor = colors.first().copy(alpha = 0.5f),
                spotColor = colors.first().copy(alpha = 0.5f)
            )
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(colors))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Color.White.copy(alpha = if (enabled) 1f else 0.6f),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

/**
 * The frustration shield: shows the personal uninstall code (with Copy),
 * an optional Device Admin lock that blocks uninstall system-wide, and a
 * paste-the-code field that — only when the code matches — removes the
 * admin and opens the system uninstall dialog.
 */
@Composable
private fun UninstallProtectionCard() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val code by Store.uninstallCode.collectAsState()

    var adminActive by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            adminActive = try {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                    as DevicePolicyManager
                dpm.isAdminActive(ComponentName(context, FocusLockAdmin::class.java))
            } catch (_: Exception) {
                false
            }
            delay(2000)
        }
    }

    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var cooldownEndsAt by remember { mutableLongStateOf(0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val history by Store.history.collectAsState()
    LaunchedEffect(cooldownEndsAt) {
        if (cooldownEndsAt > 0L) {
            while (System.currentTimeMillis() < cooldownEndsAt) {
                delay(250)
                nowMs = System.currentTimeMillis()
            }
            nowMs = System.currentTimeMillis()
        }
    }

    Card {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.uninst_section_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (adminActive) "✅" else "❌", modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            if (adminActive) R.string.uninst_status_on
                            else R.string.uninst_status_off
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.uninst_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val totalHeld = history.sumOf { it.heldMs }
                    if (totalHeld > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(
                                R.string.uninst_streak_fmt,
                                LockdownService.formatDuration(totalHeld)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                if (!adminActive) {
                    TextButton(onClick = { requestDeviceAdminProtection(context) }) {
                        Text(stringResource(R.string.uninst_protect_btn))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // The code itself is never shown again after first open — the
            // owner saved/copied it at onboarding. Here it is only entered.
            OutlinedTextField(
                value = entered,
                onValueChange = { entered = it; error = null },
                label = { Text(stringResource(R.string.uninst_paste_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace)
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NebulaGradientButton(
                    text = stringResource(R.string.uninst_paste),
                    modifier = Modifier.weight(1f),
                    muted = true
                ) {
                    clipboard.getText()?.text?.let {
                        entered = it.trim()
                        error = null
                    }
                }
                NebulaGradientButton(
                    text = if (cooldownEndsAt > nowMs && cooldownEndsAt > 0L) {
                        stringResource(
                            R.string.uninst_cooldown_fmt,
                            ((cooldownEndsAt - nowMs + 999) / 1000).toInt()
                        )
                    } else {
                        stringResource(R.string.uninst_btn)
                    },
                    modifier = Modifier.weight(1f),
                    enabled = if (cooldownEndsAt > 0L) {
                        nowMs >= cooldownEndsAt
                    } else {
                        entered.isNotBlank()
                    },
                    danger = true
                ) {
                    if (cooldownEndsAt == 0L) {
                        if (entered.trim().uppercase() == code.trim().uppercase()) {
                            cooldownEndsAt = System.currentTimeMillis() + 30_000L
                            nowMs = System.currentTimeMillis()
                            error = null
                        } else {
                            error = context.getString(R.string.uninst_wrong)
                        }
                        return@NebulaGradientButton
                    }
                    if (entered.trim().uppercase() == code.trim().uppercase()) {
                        if (Store.session.value != null) {
                            SessionManager.release(context, "uninstall")
                        }
                        SessionManager.showOwnLauncherIcon(context)
                        try {
                            val dpm = context.getSystemService(
                                Context.DEVICE_POLICY_SERVICE
                            ) as DevicePolicyManager
                            val admin = ComponentName(
                                context, FocusLockAdmin::class.java
                            )
                            if (dpm.isAdminActive(admin)) {
                                dpm.removeActiveAdmin(admin)
                            }
                        } catch (_: Exception) {
                        }
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_DELETE,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    } else {
                        error = context.getString(R.string.uninst_wrong)
                    }
                }
            }
            error?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun AdminRescueCard() {
    val context = LocalContext.current
    var listening by remember { mutableStateOf(RescueVoiceService.isRunning) }
    LaunchedEffect(Unit) {
        while (true) {
            listening = RescueVoiceService.isRunning
            delay(2000)
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            RescueVoiceService.start(context)
            listening = true
        }
    }

    Card {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.rescue_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.rescue_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "“I am admin Sher Ali”",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (listening) "✅" else "❌", modifier = Modifier.width(30.dp))
                Text(
                    stringResource(
                        if (listening) R.string.rescue_on else R.string.rescue_off
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    if (listening) {
                        RescueVoiceService.stop(context)
                        listening = false
                    } else if (ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        RescueVoiceService.start(context)
                        listening = true
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text(
                        stringResource(
                            if (listening) R.string.rescue_disable
                            else R.string.rescue_enable
                        )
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

    PageScaffold(stringResource(R.string.history_title), onBack) {
        if (history.isEmpty()) {
            Text(
                stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        history.forEach { h ->
            Card {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        stringResource(
                            if (h.mode == "FULL") R.string.history_mode_full
                            else R.string.history_mode_block
                        ),
                        style = MaterialTheme.typography.titleSmall
                    )
                    val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                    Text(
                        stringResource(
                            R.string.history_wanted_held,
                            LockdownService.formatDuration(h.durationMs),
                            LockdownService.formatDuration(h.heldMs)
                        ),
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
    PageScaffold(stringResource(R.string.about_title), onBack) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.about_how_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.about_how_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.about_privacy_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.about_privacy_body),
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
    val errValid = stringResource(R.string.err_number_valid)
    val errDuplicate = stringResource(R.string.err_number_duplicate)
    val fallbackName = stringResource(R.string.manual_name_fallback, existing.size + 1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.manual_name_label)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it.filter { c -> c.isDigit() || c == '+' }.take(16) },
                    label = { Text(stringResource(R.string.manual_number_label)) },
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
                        error = errValid
                    normalized in existing ->
                        error = errDuplicate
                    else -> onDone(
                        WhitelistEntry(
                            name = name.trim().ifEmpty { fallbackName },
                            number = number.trim()
                        )
                    )
                }
            }) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }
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
        title = { Text(stringResource(R.string.picker_title)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onQuickSocial) { Text(stringResource(R.string.picker_select_social)) }
                    TextButton(onClick = onClear) { Text(stringResource(R.string.diag_clear)) }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.picker_search)) },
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
                            stringResource(R.string.picker_no_match),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.picker_done)) } }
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

private fun addWhitelistEntry(context: Context, entry: WhitelistEntry, onError: (String) -> Unit) {
    val normalized = normalizeNumber(entry.number)
    if (normalized == null || normalized.length < 6) {
        onError(context.getString(R.string.err_contact_no_number))
        return
    }
    val current = Store.whitelist.value
    if (current.size >= 10) {
        onError(context.getString(R.string.err_whitelist_max))
        return
    }
    if (current.any { normalizeNumber(it.number) == normalized }) {
        onError(context.getString(R.string.err_number_duplicate))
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
