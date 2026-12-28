package io.github.nolte.kamerplanter.feature.plants

import io.github.nolte.kamerplanter.core.connection.TenantRole

/**
 * Which of the diary's write actions are worth offering to this reader (#12).
 *
 * What is *offered*, not what is *permitted*: the instance decides that, and answers a write
 * it does not permit with a 403 the page already turns into a sentence. This only keeps the
 * page from holding out a button whose every press ends in that sentence.
 */
data class DiaryPermissions(
    /** Writing a new entry. */
    val canCompose: Boolean,
    /** Rewriting an existing one. */
    val canEdit: Boolean,
    val canDelete: Boolean,
)

/**
 * The one place the role becomes a set of diary actions.
 *
 * Mirrors the instance's own matrix for `diary-entry`: a viewer reads, a grower also creates
 * and updates, and only a lead deletes.
 *
 * An unknown role — a connection stored before the role was kept, or a role this build cannot
 * read — offers everything, exactly as the page did before it knew roles at all. Guessing
 * down would take the diary away from someone who has it and leave them nothing to press;
 * guessing up costs a refused write and the sentence that explains it.
 */
fun diaryPermissionsFor(role: TenantRole?): DiaryPermissions = when (role) {
    TenantRole.VIEWER -> DiaryPermissions(canCompose = false, canEdit = false, canDelete = false)
    TenantRole.GROWER -> DiaryPermissions(canCompose = true, canEdit = true, canDelete = false)
    TenantRole.LEAD, null -> DiaryPermissions(canCompose = true, canEdit = true, canDelete = true)
}
