package io.github.nolte.kamerplanter.core.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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

    /** Brings back a notification whose answer did not get through, with a note that says so. */
    fun showFailed(message: Message)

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

    override fun show(messages: List<Message>) = show(messages, note = null)

    override fun showFailed(message: Message) =
        show(listOf(message), note = context.getString(R.string.message_answer_failed))

    // Without the permission Android drops the notification; nothing is thrown, and
    // `CheckNotifications` asked before.
    @SuppressLint("MissingPermission")
    private fun show(messages: List<Message>, note: String?) {
        if (messages.isEmpty()) return
        prepare()
        // One of them sounds for all (R9). Not the first come what may: its channel may be
        // the one the user silenced or blocked.
        val sounding = messages.firstOrNull { it.kind.channel.isAudible() }
        messages.forEach { manager.notify(it.tag, MESSAGE_ID, notification(it, note, isSilent = it != sounding)) }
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

    private fun notification(message: Message, note: String?, isSilent: Boolean): Notification {
        val channel = message.kind.channel
        val wording = message.wording(context)
        return builder(channel)
            .setContentTitle(wording.title)
            .setContentText(note ?: wording.text)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(listOfNotNull(note, wording.detail).joinToString("\n")),
            )
            .setContentIntent(open(message))
            .apply { if (message.canAnswer) Answer.entries.forEach { addAction(0, it.label(), send(message, it)) } }
            .setCategory(message.kind.category)
            .setSilent(isSilent)
            // What a locked phone shows instead, if Android is set to hide the rest (R12).
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                builder(channel)
                    .setContentTitle(context.getString(channel.publicTitle))
                    .setContentIntent(open(message))
                    .build(),
            )
            .build()
    }

    /** Holds the group together. Constant, so it never has to be brought up to date. */
    private fun summary(channel: Channel): Notification = builder(channel)
        .setContentTitle(context.getString(R.string.message_summary))
        .setGroupSummary(true)
        // A tap on the folded group opens the app. Going away with it, the summary would take
        // every message along, and a task or a frost warning is found nowhere else in the app.
        .setAutoCancel(false)
        .setSilent(true)
        .setContentIntent(launch()?.let(::openActivity))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

    private fun builder(channel: Channel) = NotificationCompat.Builder(context, channel.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setGroup(GROUP)
        .setAutoCancel(true)

    /** Straight to the activity: Android forbids a notification to reach it by a detour. */
    private fun open(message: Message): PendingIntent? =
        launch()?.setAction(ACTION_OPEN_MESSAGE)?.putMessage(message)?.let(::openActivity)

    private fun launch(): Intent? = context.packageManager.getLaunchIntentForPackage(context.packageName)

    private fun openActivity(intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, 0, intent, PENDING_INTENT_FLAGS)

    private fun send(message: Message, answer: Answer): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, AnswerReceiver::class.java).setAction(answer.name).putMessage(message),
        PENDING_INTENT_FLAGS,
    )

    private fun Answer.label(): String = context.getString(
        when (this) {
            Answer.DONE -> R.string.message_action_done
            Answer.TOMORROW -> R.string.message_action_tomorrow
        },
    )

    private companion object {
        const val GROUP = "inbox"
        const val SUMMARY_TAG = "summary"

        /** Tags tell the notifications apart, so one number serves them all. */
        const val MESSAGE_ID = 1

        /** Updated, because the tag outlives the occasion the last one was about. */
        const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
