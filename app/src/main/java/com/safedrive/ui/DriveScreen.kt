package com.safedrive.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.safedrive.contract.DrivePhase
import com.safedrive.contract.SafeDrive
import com.safedrive.contract.VoiceState
import com.safedrive.ui.components.PrimaryButton
import com.safedrive.ui.components.SecondaryButton
import com.safedrive.ui.components.StatusChip
import com.safedrive.ui.theme.LocalReduceMotion
import com.safedrive.ui.theme.Night
import com.safedrive.ui.theme.NightIcons

/** SPEC 5: drive-screen buttons have a touch area of at least 76dp. */
val DriveButtonHeight = 76.dp

/**
 * The talk circle on its own, listening to the voice state. A tap anywhere = start listening (a tap
 * while busy = stop). Used by the voice trial in the wizard; [DriveModeScreen] is the full screen.
 */
@Composable
fun DriveScreen(onTalk: () -> Unit = { SafeDrive.voice.startListening() }, onState: (VoiceState) -> Unit = {}) {
    var state by remember { mutableStateOf(VoiceState.IDLE) }
    val latestOnState by rememberUpdatedState(onState)
    DisposableEffect(Unit) {
        SafeDrive.voice.setStateListener { state = it; latestOnState(it) }
        onDispose { SafeDrive.voice.setStateListener(null) }
    }
    Box(Modifier.fillMaxSize().clickable { onTalk() }, contentAlignment = Alignment.Center) {
        TalkOrb(state)
    }
}

/**
 * Drive screen (SPEC 5): status chip, the talk circle, a few words for the state, and two big
 * buttons. Shows state only, never message content. Stateless, so it can be tested.
 */
@Composable
fun DriveModeScreen(
    state: VoiceState,
    chip: String,
    onTalk: () -> Unit,
    onStop: () -> Unit,
    onExit: () -> Unit,
    phase: DrivePhase = DrivePhase.NONE,
) {
    val labels = DriveUi.labels(state, phase)
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("מצב נהיגה", style = MaterialTheme.typography.headlineMedium, color = Night.Text, modifier = Modifier.weight(1f))
            StatusChip(chip)
        }
        // The whole middle is the tap target (SPEC 5: a tap anywhere = start listening). Mid-conversation
        // it does nothing: only "עצור" stops (DriveUi.talkEnabled).
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .clickable(enabled = DriveUi.talkEnabled(state)) { onTalk() }
                .testTag("talkArea"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            TalkOrb(state)
            Spacer(Modifier.height(24.dp))
            Text(labels.hint, style = MaterialTheme.typography.bodyLarge, color = Night.TextMuted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(labels.big, style = MaterialTheme.typography.displaySmall, color = Night.Text, textAlign = TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton(
                "עצור", onStop, icon = NightIcons.Stop, enabled = DriveUi.stopEnabled(state), height = DriveButtonHeight,
                modifier = Modifier.weight(1f).testTag("stopButton"),
            )
            SecondaryButton(
                "יציאה", onExit, icon = Icons.AutoMirrored.Filled.ExitToApp, height = DriveButtonHeight,
                modifier = Modifier.weight(1f).testTag("exitButton"),
            )
        }
    }
}

/**
 * The turquoise circle (240dp) with an icon and the state word. Idle: dimmed and still. Listening:
 * two rings grow and fade every 2.4 s. Thinking: an arc turns slowly. Speaking: sound bars.
 * With animations turned off in the system, every state is still.
 */
@Composable
fun TalkOrb(state: VoiceState) {
    val reduceMotion = LocalReduceMotion.current
    val labels = DriveUi.labels(state)
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "pulse",
    )
    val turn by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "turn",
    )
    val bars by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "bars",
    )
    val active = state != VoiceState.IDLE

    Box(
        modifier = Modifier.size(320.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val base = 120.dp.toPx() // the circle's radius
            when {
                reduceMotion -> Unit
                state == VoiceState.LISTENING -> for (offset in listOf(0f, 0.5f)) {
                    val p = (pulse + offset) % 1f
                    drawCircle(Night.Accent.copy(alpha = 0.45f * (1f - p)), radius = base * (1f + 0.3f * p), style = Stroke(3.dp.toPx()))
                }
                state == VoiceState.THINKING -> drawArc(
                    Night.Accent, startAngle = turn, sweepAngle = 90f, useCenter = false,
                    topLeft = center.copy(center.x - base - 12.dp.toPx(), center.y - base - 12.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size((base + 12.dp.toPx()) * 2, (base + 12.dp.toPx()) * 2),
                    style = Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
        }
        Column(
            modifier = Modifier
                .size(240.dp)
                .background(if (active) Night.Accent else Night.Accent.copy(alpha = 0.18f), CircleShape),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val content = if (active) Night.OnAccent else Night.Text
            if (state == VoiceState.SPEAKING) {
                SoundBars(if (reduceMotion) 0.6f else bars, content)
            } else {
                Icon(NightIcons.Mic, contentDescription = null, tint = content, modifier = Modifier.size(56.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(labels.orb, style = MaterialTheme.typography.headlineLarge, color = content)
        }
    }
}

@Composable
private fun SoundBars(level: Float, color: androidx.compose.ui.graphics.Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        // Each bar moves on its own phase so they look like a voice, not a single pulse.
        for (phase in listOf(0.2f, 0.9f, 0.5f, 0.75f)) {
            val h = 16f + 40f * ((level + phase) % 1f)
            Box(Modifier.width(8.dp).height(h.dp).background(color, RoundedCornerShape(4.dp)))
        }
    }
}
