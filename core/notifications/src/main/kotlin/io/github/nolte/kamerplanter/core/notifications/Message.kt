package io.github.nolte.kamerplanter.core.notifications

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

/** What a message is about. It decides the wording and the channel. */
enum class MessageKind { CARE, OVERDUE_WATERING, TASK_DUE, TASK_ASSIGNED, FROST, GENERAL }

/**
 * One notification as the user meets it: what it says, where it leads, how it is answered.
 *
 * Serializable because it travels with the notification itself. A tap or an answer may arrive
 * hours later in a new process, and asking the instance again what it was about could fail.
 */
@Serializable
data class Message(
    /** Names the notification on the phone; a later message with the same tag replaces it. */
    val tag: String,
    /** Names the occasion, so it is announced once: the tag plus the day it is about. */
    val occasion: String,
    val kind: MessageKind,
    /** The inbox entry an answer goes to. */
    val entryKey: String,
    /** The plant's name, the task's name, or for an unknown kind the instance's own title. */
    val title: String,
    /** The instance's own words, in the language it wrote them. */
    val body: String,
    val plantKey: String? = null,
    val careKind: String? = null,
    val taskKey: String? = null,
    /** The due day, or the date a frost warning names. */
    @Serializable(with = LocalDateSerializer::class) val day: LocalDate? = null,
    val minTemperature: Double? = null,
    /** "Done" and "Remind me tomorrow" are offered. */
    val canAnswer: Boolean = false,
    /** The instance and tenant it came from, the only ones an answer may go to. */
    val instance: String = "",
) {
    val isCare: Boolean get() = kind == MessageKind.CARE || kind == MessageKind.OVERDUE_WATERING

    companion object
}

internal object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
