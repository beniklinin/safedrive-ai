package com.safedrive.system

import com.safedrive.contract.SourceApp

/** What the user chose in settings about incoming messages. */
data class MessageSettings(val enabledApps: Set<SourceApp>, val muteGroups: Boolean) {
    companion object {
        /** Defaults: every supported app on, groups read (as before the settings screen). */
        val DEFAULT = MessageSettings(setOf(SourceApp.WHATSAPP, SourceApp.SMS), muteGroups = false)
    }
}

/** Pure: whether a parsed message goes on to the brain. A filtered one is dropped right away, in memory. */
object MessageFilter {
    fun accept(app: SourceApp, isGroup: Boolean, settings: MessageSettings): Boolean =
        app in settings.enabledApps && !(isGroup && settings.muteGroups)
}
