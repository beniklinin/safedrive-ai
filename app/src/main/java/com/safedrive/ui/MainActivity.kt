package com.safedrive.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.contract.SafeDrive
import com.safedrive.contract.VoiceState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DriveScreen() }
    }
}

/** טיוטה ראשונה של מסך הנהיגה: עיגול שמשנה צבע לפי onStateChange, לחיצה בכל מקום = התחל להקשיב. */
@Composable
fun DriveScreen() {
    var state by remember { mutableStateOf(VoiceState.IDLE) }

    DisposableEffect(Unit) {
        SafeDrive.voice.setStateListener { state = it }
        onDispose { SafeDrive.voice.setStateListener(null) }
    }

    val (color, label) = when (state) {
        VoiceState.IDLE -> Color(0xFF616161) to "ממתין"
        VoiceState.LISTENING -> Color(0xFF1E88E5) to "מקשיב..."
        VoiceState.THINKING -> Color(0xFF8E24AA) to "חושב..."
        VoiceState.SPEAKING -> Color(0xFF43A047) to "מדבר"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .clickable { SafeDrive.voice.startListening() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(240.dp).background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = Color.White, fontSize = 28.sp)
        }
    }
}
