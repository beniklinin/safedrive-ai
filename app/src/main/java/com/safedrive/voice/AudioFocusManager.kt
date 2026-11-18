package com.safedrive.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Pauses music / navigation audio while we listen or speak (spec 2.3 Audio Focus).
 * GAIN_TRANSIENT (pause) rather than MAY_DUCK: ducked music still hurts recognition in a car.
 * Reference-counted so overlapping speak/listen calls don't release focus early.
 */
class AudioFocusManager(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .build()
    private var holders = 0

    @Synchronized
    fun acquire() {
        if (holders++ == 0) audioManager.requestAudioFocus(request)
    }

    @Synchronized
    fun release() {
        if (holders > 0 && --holders == 0) audioManager.abandonAudioFocusRequest(request)
    }
}
