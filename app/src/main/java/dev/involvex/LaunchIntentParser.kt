package dev.involvex

import android.content.Intent
import dev.involvex.data.repository.SharedWatchDraft
import dev.involvex.data.repository.SharedWatchParser
import dev.involvex.work.NotificationHelper

sealed interface LaunchAction {
    data class DeepLink(val itemId: String) : LaunchAction
    data class ShareWatch(val draft: SharedWatchDraft) : LaunchAction
    data object SyncAll : LaunchAction
    data object OpenDiscover : LaunchAction
}

object LaunchIntentParser {
    const val ACTION_SYNC_ALL = "dev.involvex.repopulse.action.SYNC_ALL"
    const val ACTION_OPEN_DISCOVER = "dev.involvex.repopulse.action.OPEN_DISCOVER"

    fun parse(intent: Intent?): LaunchAction? {
        if (intent == null) return null
        intent.getStringExtra(NotificationHelper.EXTRA_ITEM_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { return LaunchAction.DeepLink(it) }

        when (intent.action) {
            ACTION_SYNC_ALL -> return LaunchAction.SyncAll
            ACTION_OPEN_DISCOVER -> return LaunchAction.OpenDiscover
            Intent.ACTION_SEND -> {
                if (intent.type != null && intent.type != "text/plain") return null
                val draft = SharedWatchParser.parseShare(
                    text = intent.getStringExtra(Intent.EXTRA_TEXT),
                    subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                ) ?: return null
                return LaunchAction.ShareWatch(draft)
            }
        }
        return null
    }
}
