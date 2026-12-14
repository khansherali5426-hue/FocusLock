package com.focuslock.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.R
import com.focuslock.app.service.LockdownService
import kotlinx.coroutines.delay

// Nebula palette: deep-space violet / magenta galaxies.
private val PHONE_LIGHT = Color(0xFFC4B5FD)
private val PHONE_MID = Color(0xFF7C3AED)
private val PHONE_DARK = Color(0xFF4C1D95)
private val APP_LIGHT = Color(0xFFF0ABFC)
private val APP_MID = Color(0xFFC026D3)
private val APP_DARK = Color(0xFF701A75)
private val LOCKED_LIGHT = Color(0xFFFDBA74)
private val LOCKED_MID = Color(0xFFEA580C)
private val LOCKED_DARK = Color(0xFF9A3412)
private val DEAD_LIGHT = Color(0xFF7A7296)
private val DEAD_MID = Color(0xFF504868)
private val DEAD_DARK = Color(0xFF372F4D)
private val LOCKED_TEXT = Color(0xFFFFA726)

/**
 * Front page: one timer, two 3D round buttons, one gear.
 *  - left  → full phone lockdown (confirm dialog)
 *  - right → App Block panel (full feature set, see AppBlockScreen)
 *  - gear  → Settings
 */
@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    var appBlockOpen by remember { mutableStateOf(false) }
    if (appBlockOpen) {
        AppBlockScreen(onBack = { appBlockOpen = false })
    } else {
        HomeContent(
            onOpenSettings = onOpenSettings,
            onOpenAppBlock = { appBlockOpen = true }
        )
    }
}

@Composable
private fun HomeContent(onOpenSettings: () -> Unit, onOpenAppBlock: () -> Unit) {
    val context = LocalContext.current
    val session by Store.session.collectAsState()
    val whitelist by Store.whitelist.collectAsState()

    // Permission/heartbeat states re-read on a slow poll so captions stay
    // truthful after coming back from system Settings.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick

    var timerMs by remember { mutableLongStateOf(30L * 60_000L) }
    var confirmFull by remember { mutableStateOf(false) }
    var customTimerOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val shieldOk = SessionManager.isShieldEnabled(context)
    val shieldAlive = SessionManager.isShieldAlive(context)
    val phoneStateOk = androidx.core.content.ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.READ_PHONE_STATE
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val numbersOk = whitelist.size >= SessionManager.requiredWhitelistSize
    val idle = session == null

    val fullReady = idle && shieldOk && shieldAlive && numbersOk && phoneStateOk
    // Right button only opens the panel — app selection happens inside it —
    // so it needs just the shield, not a pre-selected app list.
    val appReady = idle && shieldOk && shieldAlive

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
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            // -------------------------------------------------------- top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Focus",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = CircleShape,
                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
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
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .clickable { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("⚙", fontSize = 22.sp, color = Color.White)
                }
            }

            // ----------------------------------------------- timer / status
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (idle) {
                    Text(
                        stringResource(R.string.home_focus_timer),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 3.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        LockdownService.formatDuration(timerMs),
                        fontSize = 72.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(10.dp))
                    TimerPresetsRow(
                        selectedMs = timerMs,
                        onSelect = { timerMs = it },
                        onCustom = { customTimerOpen = true }
                    )
                    Spacer(Modifier.height(16.dp))
                    StatusLine(
                        shieldOk = shieldOk,
                        shieldAlive = shieldAlive,
                        phoneStateOk = phoneStateOk,
                        numbersOk = numbersOk
                    )
                } else {
                    Text(
                        if (session?.mode == Mode.FULL) stringResource(R.string.active_full)
                        else stringResource(R.string.active_block),
                        style = MaterialTheme.typography.labelLarge,
                        color = LOCKED_TEXT,
                        letterSpacing = 3.sp
                    )
                    SessionCountdownText()
                    Text(
                        stringResource(R.string.active_no_stop),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // -------------------------------------------- the two 3D buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundModeButton(
                    modifier = Modifier.weight(1f),
                    light = PHONE_LIGHT, mid = PHONE_MID, dark = PHONE_DARK,
                    label = stringResource(R.string.btn_phone_lock),
                    glyph = Glyph.PHONE,
                    ready = fullReady,
                    active = session?.mode == Mode.FULL,
                    onClick = { confirmFull = true }
                )
                RoundModeButton(
                    modifier = Modifier.weight(1f),
                    light = APP_LIGHT, mid = APP_MID, dark = APP_DARK,
                    label = stringResource(R.string.btn_app_lock),
                    glyph = Glyph.APPS,
                    ready = appReady,
                    active = session?.mode == Mode.APPBLOCK,
                    onClick = onOpenAppBlock
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                when {
                    !idle -> stringResource(R.string.home_hint_locked)
                    !shieldOk -> stringResource(R.string.home_hint_shield_off)
                    !shieldAlive -> stringResource(
                        R.string.home_hint_shield_not_running
                    )
                    else -> stringResource(R.string.home_hint_ready)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (idle && (!shieldOk || !shieldAlive))
                    MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    // ------------------------------------------------------------- dialogs
    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Focus") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(android.R.string.ok)) } }
        )
    }

    if (confirmFull) {
        AlertDialog(
            onDismissRequest = { confirmFull = false },
            title = { Text(stringResource(R.string.home_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.home_confirm_body,
                        LockdownService.formatDuration(timerMs),
                        whitelist.size
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFull = false
                    SessionManager.start(context, Mode.FULL, timerMs, emptySet())
                        ?.let { message = it }
                }) { Text(stringResource(R.string.dialog_start)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFull = false }) { Text(stringResource(android.R.string.cancel)) }
            }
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
}

@Composable
private fun StatusLine(
    shieldOk: Boolean,
    shieldAlive: Boolean,
    phoneStateOk: Boolean,
    numbersOk: Boolean
) {
    val text = when {
        !shieldOk -> stringResource(R.string.home_status_shield_off)
        !shieldAlive -> stringResource(R.string.home_status_shield_not_running)
        !numbersOk && !phoneStateOk -> stringResource(
            R.string.home_status_numbers_and_call,
            SessionManager.requiredWhitelistSize
        )
        !numbersOk -> stringResource(
            R.string.home_status_numbers_only,
            SessionManager.requiredWhitelistSize
        )
        !phoneStateOk -> stringResource(R.string.home_status_call_only)
        else -> stringResource(R.string.home_status_ready)
    }
    val error = !shieldOk || !shieldAlive
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

// ------------------------------------------------------------- nebula bg

/** Deep-space backdrop: violet/magenta/cyan nebula blobs + faint stars. */
@Composable
fun NebulaBackground(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Nebula clouds
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF6D28D9).copy(alpha = 0.50f), Color.Transparent),
                center = Offset(w * 0.10f, h * 0.02f), radius = w * 0.80f
            ),
            radius = w * 0.80f,
            center = Offset(w * 0.10f, h * 0.02f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFC026D3).copy(alpha = 0.34f), Color.Transparent),
                center = Offset(w * 0.98f, h * 0.88f), radius = w * 0.75f
            ),
            radius = w * 0.75f,
            center = Offset(w * 0.98f, h * 0.88f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF0891B2).copy(alpha = 0.20f), Color.Transparent),
                center = Offset(w * 0.88f, h * 0.14f), radius = w * 0.45f
            ),
            radius = w * 0.45f,
            center = Offset(w * 0.88f, h * 0.14f)
        )
        // Stars: (x fraction, y fraction, alpha)
        val stars = listOf(
            Triple(0.07f, 0.30f, 0.8f), Triple(0.22f, 0.12f, 0.5f),
            Triple(0.34f, 0.42f, 0.35f), Triple(0.55f, 0.08f, 0.65f),
            Triple(0.68f, 0.30f, 0.4f), Triple(0.82f, 0.52f, 0.55f),
            Triple(0.15f, 0.62f, 0.45f), Triple(0.45f, 0.70f, 0.3f),
            Triple(0.62f, 0.58f, 0.5f), Triple(0.90f, 0.72f, 0.35f),
            Triple(0.28f, 0.85f, 0.4f), Triple(0.75f, 0.90f, 0.45f)
        )
        stars.forEach { (x, y, a) ->
            drawCircle(
                color = Color.White.copy(alpha = a),
                radius = w * 0.0016f,
                center = Offset(w * x, h * y)
            )
        }
    }
}

// ------------------------------------------------------------- 3D buttons

private enum class Glyph { PHONE, APPS }

/**
 * Big round mode button with a 3D look: radial light-from-top-left gradient,
 * glossy highlight, bottom rim shadow, glowing drop shadow, and a press
 * squash. Grey-purple and inert until ready; orange while its session runs.
 */
@Composable
private fun RoundModeButton(
    modifier: Modifier,
    light: Color,
    mid: Color,
    dark: Color,
    label: String,
    glyph: Glyph,
    ready: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    val (l, m, d) = when {
        active -> Triple(LOCKED_LIGHT, LOCKED_MID, LOCKED_DARK)
        ready -> Triple(light, mid, dark)
        else -> Triple(DEAD_LIGHT, DEAD_MID, DEAD_DARK)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(136.dp)
                .graphicsLayer {
                    val s = if (pressed) 0.93f else 1f
                    scaleX = s
                    scaleY = s
                }
                .shadow(
                    elevation = if (pressed) 6.dp else 18.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = m.copy(alpha = 0.55f),
                    spotColor = m.copy(alpha = 0.55f)
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = ready || active,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            // Sphere shading
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(l, m, d),
                        center = Offset(w * 0.36f, h * 0.28f),
                        radius = w * 1.05f
                    ),
                    radius = w / 2f,
                    center = Offset(w / 2f, h / 2f)
                )
                // Bottom rim (the dark crescent that sells the sphere)
                drawArc(
                    color = Color.Black.copy(alpha = 0.28f),
                    startAngle = 25f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(w * 0.05f, h * 0.05f),
                    size = Size(w * 0.90f, h * 0.90f),
                    style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
                )
                // Rim light ring
                drawCircle(
                    color = Color.White.copy(alpha = 0.30f),
                    radius = w / 2f - 3f,
                    center = Offset(w / 2f, h / 2f),
                    style = Stroke(width = 3f)
                )
            }
            // Glossy highlight
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .fillMaxWidth(0.55f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)
                        )
                    )
            )
            if (active) {
                Text(
                    stringResource(R.string.btn_locked),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    letterSpacing = 3.sp
                )
            } else if (glyph == Glyph.PHONE) {
                LockGlyph(
                    modifier = Modifier.size(54.dp),
                    tint = if (ready) Color.White else Color(0xFFD8D2EC),
                    holeColor = m
                )
            } else {
                AppsGlyph(
                    modifier = Modifier.size(54.dp),
                    tint = if (ready) Color.White else Color(0xFFD8D2EC)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (ready || active) MaterialTheme.colorScheme.onBackground
            else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 17.sp
        )
    }
}

/** Simple white padlock: shackle arc + body + keyhole punched in holeColor. */
@Composable
fun LockGlyph(modifier: Modifier, tint: Color, holeColor: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.10f),
            size = Size(w * 0.52f, w * 0.52f),
            style = stroke
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.40f),
            size = Size(w * 0.68f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawCircle(
            color = holeColor,
            radius = w * 0.075f,
            center = Offset(w * 0.5f, h * 0.58f)
        )
        drawRect(
            color = holeColor,
            topLeft = Offset(w * 0.475f, h * 0.58f),
            size = Size(w * 0.05f, h * 0.14f)
        )
    }
}

/** Four app squares with a slash across them = "apps blocked". */
@Composable
private fun AppsGlyph(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val w = size.width
        val cell = w * 0.34f
        val gap = w * 0.10f
        val r = CornerRadius(w * 0.08f, w * 0.08f)
        val positions = listOf(
            Offset(gap, gap),
            Offset(w - gap - cell, gap),
            Offset(gap, w - gap - cell),
            Offset(w - gap - cell, w - gap - cell)
        )
        positions.forEach { p ->
            drawRoundRect(
                color = tint,
                topLeft = p,
                size = Size(cell, cell),
                cornerRadius = r
            )
        }
        drawLine(
            color = tint,
            start = Offset(w * 0.16f, w * 0.16f),
            end = Offset(w * 0.84f, w * 0.84f),
            strokeWidth = w * 0.10f,
            cap = StrokeCap.Round
        )
    }
}
