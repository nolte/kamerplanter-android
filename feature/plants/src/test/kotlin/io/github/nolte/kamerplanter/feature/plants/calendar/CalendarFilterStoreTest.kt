package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CalendarFilterStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** One life of the app, on the file the one before it left. */
    private fun <T> run(block: suspend (CalendarFilterStore) -> T): T = runBlocking {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            folder.root.resolve("calendar.preferences_pb")
        }
        block(CalendarFilterStore(store)).also { job.cancelAndJoin() }
    }

    @Test
    fun `nothing is hidden at first, and what was hidden stays so after a restart`() {
        assertEquals(emptySet<String>(), run { it.hidden.first() })

        run {
            it.toggle("watering_forecast")
            it.toggle("moon_phase")
        }
        assertEquals(setOf("watering_forecast", "moon_phase"), run { it.hidden.first() })

        run { it.toggle("moon_phase") }
        assertEquals(setOf("watering_forecast"), run { it.hidden.first() })
    }

    @Test
    fun `a disk that fails costs the filter and nothing else`() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data = flow<Preferences> { throw IOException("disk") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("full")
        }
        val filter = CalendarFilterStore(broken)

        assertEquals(emptySet<String>(), filter.hidden.first())
        assertFalse(filter.toggle("custom"))
    }
}
