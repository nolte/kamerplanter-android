package io.github.nolte.kamerplanter.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.network.ActionOutcome
import io.github.nolte.kamerplanter.core.network.InboxClient
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.ZoneOffset
import javax.inject.Inject

/** What a care notification can be answered with. */
enum class Answer { DONE, TOMORROW }

/**
 * Sends one answer to the instance, once (R21, R22).
 *
 * Never repeated by the app: on an older instance a "Done" that did arrive would be recorded a
 * second time. The notification comes back instead and says that it failed (R23).
 */
class AnswerCare @Inject constructor(
    private val inbox: InboxClient,
    private val connections: ConnectionStore,
    private val records: NotificationRecords,
    private val publisher: NotificationPublisher,
    private val clock: Clock,
) {

    suspend operator fun invoke(message: Message, answer: Answer) {
        if (!isWanted(message)) return
        // The instance may have ended the sign-in while its notifications stayed. And a key of
        // one instance can mean something else on another.
        val isConnected = connections.connection.first()?.instance == message.instance
        val outcome = when {
            !isConnected -> ActionOutcome.Failed("not connected to the message's instance")
            answer == Answer.DONE -> inbox.confirmCare(message.entryKey, message.taskKey)
            else -> snooze(message)
        }
        withContext(NonCancellable) {
            when {
                outcome != ActionOutcome.Done -> onFailed(message)
                answer == Answer.TOMORROW -> postpone(message)
            }
        }
    }

    /** Brings [message] back with a note. Also for an answer whose fate is unknown. */
    suspend fun onFailed(message: Message) = records.publishing.withLock {
        if (isWanted(message)) publisher.showFailed(message)
    }

    /** Not left behind by an instance the user has since left, nor from before switching off. */
    private suspend fun isWanted(message: Message): Boolean =
        records.current().let { it.isOn && it.instance == message.instance }

    private suspend fun snooze(message: Message): ActionOutcome {
        val plantKey = message.plantKey
        val careKind = message.careKind
        return if (plantKey == null || careKind == null) {
            ActionOutcome.Failed("the message names no care")
        } else {
            inbox.snoozeCare(plantKey, careKind, days = 1)
        }
    }

    /**
     * An older instance leaves the inbox as it was, so the app has to remember it. Locked, or a
     * check that is just finishing would write its own memory over it.
     */
    private suspend fun postpone(message: Message) = records.publishing.withLock {
        val tomorrow = clock.instant().atOffset(ZoneOffset.UTC).toLocalDate().plusDays(1)
        records.update { record ->
            val memory = record.memory?.takeIf { it.instance == message.instance }
            if (memory == null) record else record.copy(memory = memory.postponed(message, tomorrow))
        }
    }
}

/**
 * Takes the tap on an answer. The notification goes at once, and a job carries the answer,
 * because a receiver has to be done before a slow instance is.
 */
class AnswerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val message = intent.message() ?: return
        val answer = Answer.entries.firstOrNull { it.name == intent.action } ?: return
        val publisher = context.notificationDependencies().publisher()
        publisher.remove(setOf(message.tag))
        val request = OneTimeWorkRequestBuilder<AnswerWorker>()
            .setInputData(workDataOf(KEY_MESSAGE to message.toJson(), KEY_ANSWER to answer.name))
        // Before Android 12 an expedited job is a foreground service with a notification of its
        // own. An ordinary job starts right away there as well.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        // One answer per occasion at a time; a second tap while it is on its way is the same one.
        val enqueued = WorkManager.getInstance(context)
            .enqueueUniqueWork("answer ${message.occasion}", ExistingWorkPolicy.KEEP, request.build())
        // Android may end the process as soon as the receiver is done, so it is not done before
        // the job is stored. Without the job nobody would send the answer.
        val pending = goAsync()
        enqueued.result.addListener(
            {
                if (runCatching { enqueued.result.get() }.isFailure) publisher.showFailed(message)
                pending.finish()
            },
            Runnable::run,
        )
    }

    internal companion object {
        const val KEY_MESSAGE = "message"
        const val KEY_ANSWER = "answer"
    }
}

class AnswerWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val message = inputData.getString(AnswerReceiver.KEY_MESSAGE)?.let(Message::fromJson)
        val answer = Answer.entries.firstOrNull { it.name == inputData.getString(AnswerReceiver.KEY_ANSWER) }
        if (message != null && answer != null) {
            val answerCare = applicationContext.notificationDependencies().answerCare()
            // Android runs an interrupted job again. The answer may have arrived the first time.
            if (runAttemptCount == 0) answerCare(message, answer) else answerCare.onFailed(message)
        }
        return Result.success()
    }
}

/** What Android creates by itself has to fetch what Hilt would otherwise inject. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface NotificationDependencies {
    fun check(): CheckNotifications
    fun answerCare(): AnswerCare
    fun publisher(): NotificationPublisher
}

internal fun Context.notificationDependencies(): NotificationDependencies =
    EntryPointAccessors.fromApplication(applicationContext, NotificationDependencies::class.java)
