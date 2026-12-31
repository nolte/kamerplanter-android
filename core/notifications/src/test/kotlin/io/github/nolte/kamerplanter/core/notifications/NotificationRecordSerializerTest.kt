package io.github.nolte.kamerplanter.core.notifications

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class NotificationRecordSerializerTest {

    @Test
    fun `a record survives being stored`() = runTest {
        val record = NotificationRecord(
            isOn = true,
            lastCheckMillis = 5,
            quietHours = KnownQuietHours(DEFAULT_QUIET_HOURS),
            memory = Memory("i", mapOf("o" to Announced("t", 2, LocalDate.of(2026, 12, 31)))),
        )
        val file = ByteArrayOutputStream()
        NotificationRecordSerializer.writeTo(record, file)

        val read = NotificationRecordSerializer.readFrom(file.toByteArray().inputStream())

        assertEquals(record, read)
        assertEquals(DEFAULT_QUIET_HOURS, read.quietHours?.toQuietHours())
    }

    @Test
    fun `a record it cannot read is reported as corrupt`() {
        assertThrows(CorruptionException::class.java) {
            kotlinx.coroutines.runBlocking {
                NotificationRecordSerializer.readFrom("{\"isOn\":".byteInputStream())
            }
        }
    }
}
