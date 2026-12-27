package io.github.nolte.kamerplanter.feature.plants

import io.github.nolte.kamerplanter.core.connection.TenantRole
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The role-to-diary rule (#12), against the instance's own matrix for `diary-entry`:
 * a viewer reads, a grower creates and updates, only a lead deletes.
 */
class DiaryPermissionsTest {

    @Test
    fun `a viewer is offered no diary write at all`() {
        assertEquals(
            DiaryPermissions(canCompose = false, canEdit = false, canDelete = false),
            diaryPermissionsFor(TenantRole.VIEWER),
        )
    }

    @Test
    fun `a grower writes and rewrites, and does not delete`() {
        assertEquals(
            DiaryPermissions(canCompose = true, canEdit = true, canDelete = false),
            diaryPermissionsFor(TenantRole.GROWER),
        )
    }

    @Test
    fun `a lead is offered everything`() {
        assertEquals(
            DiaryPermissions(canCompose = true, canEdit = true, canDelete = true),
            diaryPermissionsFor(TenantRole.LEAD),
        )
    }

    /**
     * Not the viewer's answer. A role nobody has told the app — a connection stored before
     * the role was kept — keeps every action it had, and the instance's 403 covers the rest.
     */
    @Test
    fun `an unknown role is offered everything, as before roles were known`() {
        assertEquals(
            DiaryPermissions(canCompose = true, canEdit = true, canDelete = true),
            diaryPermissionsFor(null),
        )
    }
}
