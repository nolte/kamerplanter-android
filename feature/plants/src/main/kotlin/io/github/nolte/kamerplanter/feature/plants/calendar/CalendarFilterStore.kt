package io.github.nolte.kamerplanter.feature.plants.calendar

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Singleton

/**
 * The categories the user has hidden from the calendar, kept until they change it (R17).
 *
 * Not tied to an instance: a category means the same on every one. What is hidden is stored and
 * not what is shown, so that a category the instance adds later is there to be seen.
 */
class CalendarFilterStore(private val store: DataStore<Preferences>) {

    /** Nothing is hidden where the file cannot be read: a lost filter is no reason to lose the calendar. */
    val hidden: Flow<Set<String>> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[HIDDEN].orEmpty() }
        .distinctUntilChanged()

    /** `false` where it could not be written, and the filter is as it was. */
    suspend fun toggle(category: String): Boolean = try {
        store.edit { preferences ->
            val hidden = preferences[HIDDEN].orEmpty()
            preferences[HIDDEN] = if (category in hidden) hidden - category else hidden + category
        }
        true
    } catch (_: IOException) {
        false
    }

    private companion object {
        val HIDDEN = stringSetPreferencesKey("hidden_categories")
    }
}

private val Context.calendarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "calendar",
    // Nothing hidden, as after installation: a lost filter is set again with a tap.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Module
@InstallIn(SingletonComponent::class)
internal object CalendarModule {

    @Provides
    @Singleton
    fun provideFilterStore(@ApplicationContext context: Context) = CalendarFilterStore(context.calendarDataStore)
}
