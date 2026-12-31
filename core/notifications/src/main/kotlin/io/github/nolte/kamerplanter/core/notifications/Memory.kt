package io.github.nolte.kamerplanter.core.notifications

import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * What the app has already told the user, for one instance.
 *
 * The inbox cannot answer that: it does not know what a phone showed, and its entries are
 * reused from one due date to the next. Only occasions that are still open are kept, so this
 * never outgrows it.
 */
@Serializable
data class Memory(
    /** The instance and tenant it belongs to. Another one starts from nothing. */
    val instance: String,
    val occasions: Map<String, Announced> = emptyMap(),
) {
    /** The same memory with one occasion put off until [day]. */
    fun postponed(message: Message, day: LocalDate): Memory {
        val announced = occasions[message.occasion] ?: Announced(message.tag)
        return copy(occasions = occasions + (message.occasion to announced.copy(postponedUntil = day)))
    }
}

@Serializable
data class Announced(
    val tag: String,
    /** The overdue level last announced; a higher one is announced again. */
    val level: Int = 0,
    /** The user asked to be reminded on this day, and has not been yet. */
    @Serializable(with = LocalDateSerializer::class) val postponedUntil: LocalDate? = null,
)
