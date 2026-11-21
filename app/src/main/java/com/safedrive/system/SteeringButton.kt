package com.safedrive.system

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

private const val TAG = "SafeDriveButton"

/**
 * Steering-wheel media button (SPEC: push-to-talk) while Drive Mode is on. Holds an active
 * MediaSession and calls [DriveModeService.listenFromButton] on a press. Logs key codes only.
 *
 * Android routes media keys to the app that last played audio, and our TTS audio belongs to the
 * TTS engine, so [start] plays half a second of silence (no audio focus: music keeps playing) to
 * become that app. Another app that plays after us takes the button back.
 */
object SteeringButton {
    private var session: MediaSession? = null

    fun start(context: Context) {
        if (session != null) return
        val app = context.applicationContext
        session = MediaSession(app, TAG).apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val event = keyEvent(mediaButtonIntent) ?: return false
                    val talk = SteeringButtonLogic.isTalkPress(event.keyCode, event.action, event.repeatCount)
                    Log.d(TAG, "key=${event.keyCode} action=${event.action} talk=$talk")
                    if (talk) DriveModeService.listenFromButton(app)
                    return SteeringButtonLogic.isTalkKey(event.keyCode)
                }
            })
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 0, 1f, SystemClock.elapsedRealtime())
                    .build(),
            )
            isActive = true
        }
        playSilence()
        Log.d(TAG, "session started")
    }

    fun stop() {
        session?.run {
            isActive = false
            release()
        }
        session = null
        Log.d(TAG, "session stopped")
    }

    @Suppress("DEPRECATION")
    private fun keyEvent(intent: Intent): KeyEvent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }

    /** Half a second of silence as media playback, without audio focus, so the system routes media keys to us. */
    private fun playSilence() {
        val rate = 16_000
        val samples = ShortArray(rate / 2)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "silence track failed: ${e::class.simpleName}")
            return
        }
        try {
            track.write(samples, 0, samples.size)
            track.setNotificationMarkerPosition(samples.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) = t.release()
                override fun onPeriodicNotification(t: AudioTrack) = Unit
            })
            track.play()
        } catch (e: Exception) {
            Log.w(TAG, "silence play failed: ${e::class.simpleName}")
            track.release()
        }
    }
}
