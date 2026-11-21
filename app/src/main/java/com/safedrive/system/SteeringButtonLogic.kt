package com.safedrive.system

import android.view.KeyEvent

/** Pure rules for the steering-wheel media button (SPEC: push-to-talk). No Android state, unit-tested. */
object SteeringButtonLogic {
    private val TALK_KEYS = setOf(
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK,
    )

    /** A key we own while Drive Mode is on (both down and up are consumed, so music doesn't toggle). */
    fun isTalkKey(keyCode: Int): Boolean = keyCode in TALK_KEYS

    /** One short press = start listening. Only the first ACTION_DOWN counts; key up and repeats are ignored. */
    fun isTalkPress(keyCode: Int, action: Int, repeatCount: Int): Boolean =
        action == KeyEvent.ACTION_DOWN && repeatCount == 0 && keyCode in TALK_KEYS
}
