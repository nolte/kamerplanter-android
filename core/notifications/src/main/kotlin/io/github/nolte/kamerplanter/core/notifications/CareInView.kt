package io.github.nolte.kamerplanter.core.notifications

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a check and the "Today" view tell each other.
 *
 * Care that falls due while the user is looking at the view appears in the list in front of
 * them, and a notification about it would say it twice (R31). Not stored: a process that is
 * gone shows nothing.
 */
@Singleton
class CareInView @Inject constructor() {

    /** Whether the user is looking at the view. */
    @Volatile
    var isShown: Boolean = false

    private val _refreshes = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * A check found care the list does not show yet. Apart from `PlantDataChanges`, which would
     * have every plant screen load again although nothing about the plants changed.
     */
    val refreshes: Flow<Unit> = _refreshes.asSharedFlow()

    fun refresh() {
        _refreshes.tryEmit(Unit)
    }
}
