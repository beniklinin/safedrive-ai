package com.safedrive.system

import com.safedrive.contract.SourceApp

/** What the user chose in settings about incoming messages. */
data class MessageSettings(val enabledApps: Set<SourceApp>, val muteGroups: Boolean) {
    companion object {
        /** Defaults: every supported app on, groups muted (SPEC 2.8; DECISIONS 2026-11-23). */
        val DEFAULT = MessageSettings(setOf(SourceApp.WHATSAPP, SourceApp.SMS), muteGroups = true)
    }
}

/** Pure: whether a parsed message goes on to the brain. A filtered one is dropped right away, in memory. */
object MessageFilter {
    fun accept(app: SourceApp, isGroup: Boolean, settings: MessageSettings): Boolean =
        app in settings.enabledApps && !(isGroup && settings.muteGroups)
}
