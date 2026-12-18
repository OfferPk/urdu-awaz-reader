package pk.offer.urduawaz

import android.app.Notification
import android.app.Person
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import pk.offer.urduawaz.core.NotificationCandidate
import pk.offer.urduawaz.core.NotificationLogic
import pk.offer.urduawaz.core.TextLogic

/**
 * Reads WhatsApp notifications for the Muse chat only and speaks them in
 * Urdu. Babar's own messages never produce a notification, so this path
 * inherently reads only Muse's messages.
 *
 * Privacy: only the configured chat title is matched, message text is
 * passed straight to the on-device voice, and nothing is stored or logged.
 * The app has no INTERNET permission, so text cannot leave the phone.
 */
class WhatsAppNotificationListener : NotificationListenerService() {

    // Newest message time already handled. Starts at connect time so the
    // history attached to the first notification is never read aloud.
    private var watermark: Long = 0L

    override fun onListenerConnected() {
        super.onListenerConnected()
        watermark = System.currentTimeMillis()
        SpeechEngine.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName != WHATSAPP_PACKAGE) return
        if (!Settings.isEnabled(this)) {
            // Messages arriving while off must not be read as a batch
            // when the app is turned back on.
            watermark = System.currentTimeMillis()
            return
        }
        // Group summaries ("5 new messages") must not double-speak.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras ?: return
        val title = extras.getString(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getString(Notification.EXTRA_TITLE)
        if (!TextLogic.isChatTitleMatch(title, Settings.chatName(this))) return

        val candidates = extractCandidates(extras, notification)
        val selection = NotificationLogic.select(
            candidates, watermark, Settings.chatName(this),
            nowMillis = System.currentTimeMillis()
        )
        watermark = selection.newWatermark
        selection.toSpeak.forEach { SpeechEngine.speakMessage(this, it) }
    }

    private fun extractCandidates(
        extras: Bundle,
        notification: Notification
    ): List<NotificationCandidate> {
        val result = mutableListOf<NotificationCandidate>()

        // MessagingStyle history: each bundle carries text + time.
        @Suppress("DEPRECATION")
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (messages != null) {
            for (item in messages) {
                val bundle = item as? Bundle ?: continue
                val text = bundle.getCharSequence("text")?.toString() ?: continue
                val time = bundle.getLong("time", 0L)
                // Sender guard data: group messages name their sender;
                // NotificationLogic drops anyone who is not Muse.
                var sender = bundle.getCharSequence("sender")?.toString()
                if (sender.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    @Suppress("DEPRECATION")
                    val person = bundle.getParcelable<Person>("sender_person")
                    sender = person?.name?.toString()
                }
                result.add(NotificationCandidate(text, time, sender))
            }
        }
        if (result.isNotEmpty()) return result

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val chosen = bigText?.takeIf { it.isNotBlank() } ?: text
        if (!chosen.isNullOrBlank()) {
            result.add(NotificationCandidate(chosen, notification.`when`))
        }
        return result
    }

    companion object {
        const val WHATSAPP_PACKAGE = "com.whatsapp"
    }
}
