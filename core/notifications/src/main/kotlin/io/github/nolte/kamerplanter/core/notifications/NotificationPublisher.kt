package io.github.nolte.kamerplanter.core.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The phone's notifications, as far as this module decides about them. */
interface NotificationPublisher {

    /** `false` while Android blocks every notification of this app. */
    fun canShow(): Boolean

    /** The tags of what is on the phone now. */
    fun onScreen(): Set<String>

    /** Makes the channels appear in the system settings, before anything was shown. */
    fun prepare()

    /** Shows [messages], replacing those with the same tag, with one sound for all of them. */
    fun show(messages: List<Message>)

    fun remove(tags: Set<String>)

    fun removeAll()
}

/** The channels, one per thing a user may want to silence on its own (R8). */
internal enum class Channel(
    val id: String,
    @StringRes val label: Int,
    @StringRes val publicTitle: Int,
) {
    CARE("care", R.string.channel_care, R.string.message_public_care),
    TASKS("tasks", R.string.channel_tasks, R.string.message_public_task),
    FROST("frost", R.string.channel_frost, R.string.message_public_frost),
    GENERAL("general", R.string.channel_general, R.string.message_public_general),
}

internal val MessageKind.channel: Channel
    get() = when (this) {
        MessageKind.CARE, MessageKind.OVERDUE_WATERING -> Channel.CARE
        MessageKind.TASK_DUE, MessageKind.TASK_ASSIGNED -> Channel.TASKS
        MessageKind.FROST -> Channel.FROST
        MessageKind.GENERAL -> Channel.GENERAL
    }

private val MessageKind.category: String
    get() = when (this) {
        MessageKind.CARE, MessageKind.OVERDUE_WATERING, MessageKind.TASK_DUE -> NotificationCompat.CATEGORY_REMINDER
        MessageKind.FROST -> NotificationCompat.CATEGORY_RECOMMENDATION
        MessageKind.TASK_ASSIGNED, MessageKind.GENERAL -> NotificationCompat.CATEGORY_STATUS
    }

/** [NotificationPublisher] over the system's notification manager. */
@Singleton
class SystemNotificationPublisher @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : NotificationPublisher {

    private val manager = NotificationManagerCompat.from(context)

    override fun canShow(): Boolean = manager.areNotificationsEnabled()

    /** Default importance: a sound, but never over another app (R11). */
    override fun prepare() = manager.createNotificationChannelsCompat(
        Channel.entries.map {
            NotificationChannelCompat.Builder(it.id, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(it.label))
                .build()
        },
    )

    // Without the permission Android drops the notification; nothing is thrown, and
    // `CheckNotifications` asked before.
    @SuppressLint("MissingPermission")
    override fun show(messages: List<Message>) {
        if (messages.isEmpty()) return
        prepare()
        // One of them sounds for all (R9). Not the first come what may: its channel may be
        // the one the user silenced or blocked.
        val sounding = messages.firstOrNull { it.kind.channel.isAudible() }
        messages.forEach { manager.notify(it.tag, MESSAGE_ID, notification(it, isSilent = it != sounding)) }
        manager.notify(SUMMARY_TAG, MESSAGE_ID, summary((sounding ?: messages.first()).kind.channel))
    }

    override fun remove(tags: Set<String>) {
        if (tags.isEmpty()) return
        tags.forEach { manager.cancel(it, MESSAGE_ID) }
        // Android takes the summary away when the user clears a group, not when the app does.
        if ((onScreen() - tags).isEmpty()) manager.cancel(SUMMARY_TAG, MESSAGE_ID)
    }

    override fun onScreen(): Set<String> =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .mapNotNull { it.tag }.toSet() - SUMMARY_TAG

    override fun removeAll() = manager.cancelAll()

    private fun Channel.isAudible(): Boolean = manager.getNotificationChannelCompat(id)
        .let { it == null || it.importance >= NotificationManagerCompat.IMPORTANCE_DEFAULT }

    private fun notification(message: Message, isSilent: Boolean): Notification {
        val channel = message.kind.channel
        val wording = message.wording(context)
        return builder(channel)
            .setContentTitle(wording.title)
            .setContentText(wording.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(wording.detail))
            .setCategory(message.kind.category)
            .setSilent(isSilent)
            // What a locked phone shows instead, if Android is set to hide the rest (R12).
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(builder(channel).setContentTitle(context.getString(channel.publicTitle)).build())
            .build()
    }

    /** Holds the group together. Constant, so it never has to be brought up to date. */
    private fun summary(channel: Channel): Notification = builder(channel)
        .setContentTitle(context.getString(R.string.message_summary))
        .setGroupSummary(true)
        .setSilent(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

    private fun builder(channel: Channel) = NotificationCompat.Builder(context, channel.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setGroup(GROUP)
        .setAutoCancel(true)
        .setContentIntent(openApp())

    private fun openApp(): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }

    private companion object {
        const val GROUP = "inbox"
        const val SUMMARY_TAG = "summary"

        /** Tags tell the notifications apart, so one number serves them all. */
        const val MESSAGE_ID = 1
    }
}
