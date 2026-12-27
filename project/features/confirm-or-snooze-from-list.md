---
id: F-14
title: Confirm or snooze a reminder from the list, with undo
status: draft
roadmap_item: R-9
sprint: null
created: 2026-12-27
ended: null
verifies_sprint_value: null
consistency_check:
  - performed_at: 2026-12-27
    agent_version: feature-consistency-reviewer@d9210d1
    findings:
      - kind: overlap
        target: F-13 acceptance-6, -7 ↔ F-14 acceptance-3, -4, -7
        resolution: proceed
      - kind: drift
        target: project/requirements/todays-care.md R12 ("or the app" dropped)
        resolution: proceed
      - kind: drift
        target: core/network/.../PlantActions.kt:146-162 (four outcomes folded into one)
        resolution: proceed
      - kind: drift
        target: core/network/openapi/openapi.json snooze route ("a due care reminder")
        resolution: revisit-after a snooze of an upcoming reminder is tried against a test instance
      - kind: prior-art
        target: core/network/.../NetworkPlantActionsClient.kt:190-200 (confirm route)
        resolution: proceed
      - kind: prior-art
        target: core/network/.../PlantDataChanges.kt:10-25
        resolution: proceed
      - kind: prior-art
        target: feature/plants/.../PlantDetailScreen.kt:952-953 (ask-before convention)
        resolution: proceed
---

## Description

Seeing what is due is half of the round; the other half is saying "done" without opening
each plant. From the Today list (F-13) the user confirms a reminder with one tap, or snoozes
it for one, three or seven days. Because the instance offers no way to take either back, the
app holds the action for five seconds: the entry leaves the list at once, an "Undo" brings
it back, and only when that time has passed is anything sent.

A confirmation here carries the kind of care and nothing else. Amounts, fertilisers and
measured values belong to roadmap item R-10. When the action does not reach the instance,
the entry returns to the list with a message, and nothing is retried in the background.

Decomposed from the confirmed requirement set in `project/requirements/todays-care.md`
(R8–R13).

## Acceptance criteria

- [ ] **acceptance-1** One tap on an entry's confirm control confirms that reminder for that plant, and the request carries the reminder type only.
- [ ] **acceptance-2** Snoozing an entry offers 1, 3 or 7 days and sends the chosen number of days for that plant and reminder type.
- [ ] **acceptance-3** After a confirm or a snooze the entry leaves the list at once and "Undo" is offered for five seconds; nothing is sent to the instance before that time has passed.
- [ ] **acceptance-4** Choosing "Undo" in time puts the entry back in its place and sends nothing.
- [ ] **acceptance-5** Leaving the view, or putting the app in the background, while an action is still waiting sends that action rather than discarding it.
- [ ] **acceptance-6** Acting on a second entry while an action is still waiting sends the waiting action at once.
- [ ] **acceptance-7** An action that does not reach the instance, or that the instance refuses, puts the entry back in the list with a message saying it failed, and is not retried without the user.
- [ ] **acceptance-8** An action for a reminder the instance no longer has open reloads the list instead of putting a stale entry back.

## Test hooks

- **acceptance-1** — `core/network/src/test/.../PlantActionRequestsTest.kt`, tightened from "the field is present" to "the field is alone"; ViewModel test for the tap — pending
- **acceptance-2** — client test pinning `snooze_days` and the raw `reminder_type` string on the snooze route; ViewModel test for each of the three choices — pending
- **acceptance-3** — ViewModel test under virtual time: entry gone immediately, zero client calls before five seconds, one after — pending
- **acceptance-4** — ViewModel test under virtual time: undo inside the delay restores the entry at its index and leaves the client uncalled — pending
- **acceptance-5** — ViewModel test: the view going out of sight and the app stopping each issue the pending call, in a scope that outlives the screen — pending
- **acceptance-6** — ViewModel test under virtual time: a second action inside the delay issues the first call at once and starts its own delay — pending
- **acceptance-7** — ViewModel test with an unreachable, an unauthorised and a not-permitted client: entry restored, failure named, exactly one call made — pending
- **acceptance-8** — client test that a 400 on confirm or snooze yields an outcome of its own, which `ActionOutcome` does not have today; ViewModel test on that outcome: no entry restored, one reload issued — pending

## Consistency notes

**2026-12-27, first pass (`feature-consistency-reviewer@d9210d1`).** No overlap or
duplication with F-1 through F-12 — established by the reviewer's pass over the corpus.

**Overlap with F-13 — `proceed`.** Established from the two drafts: both features assert the
content of the same list. F-13 owns what the list shows as reported by the instance; F-14
owns what the user has done to it and not yet sent. The two meet on every reload: an entry
with an action still held is withheld from a reloaded list until the action is sent or
undone, and an entry F-14 restores is restored into whatever list is then current. F-14 is
not independently acceptable — it has no surface without F-13 — and F-13's tap target
excludes F-14's controls. Merging would put sixteen criteria in one feature and hide which
half failed.

**R12 narrowed — `proceed`.** Established: the draft's acceptance-5 said "leaving the view"
where `todays-care.md` R12 says "the view or the app". The criterion now carries both. Also
established by the reviewer (`MainActivity.kt:225-231`, `PlantDetailViewModel.kt:416`): a
tab switch does not clear the ViewModel, and every existing action runs in a scope that is
cancelled when it is cleared, so the hook was retargeted from "clearing the ViewModel" to
the two events a user can cause, and names the need for a longer-lived scope.

**Failure outcomes — `proceed`.** Established: `ActionOutcome` (`PlantActions.kt:151-162`)
separates `Unauthorized` and `NotPermitted` from `Failed(reason)`; unreachable and "no open
reminder" (a 400 on confirm, `NetworkPlantActionsClient.kt:230-232`) both arrive as `Failed`
and differ only in their free text. The draft folded everything into "put it back".
acceptance-7 now names the outcomes the type already tells apart; acceptance-8 handles the
400, which is the case
where the same reminder was confirmed on the plant page while a confirm was held here.
acceptance-8 goes beyond R13's wording; the operator confirmed it on 2026-12-27.

**A second action inside the delay — `proceed`.** Unestablished in the requirement artefact:
it does not say what happens to a held action when another entry is acted on. acceptance-6
settles it the way a single "Undo" bar implies; the operator confirmed it on 2026-12-27.

**Snooze reach — `revisit-after`.** Unestablished: whether the instance accepts a snooze for
an upcoming reminder — its route description says "a due care reminder" — or for a kind the
app lists under the neutral label. One snooze of each against a test instance would settle
it; that was not done, and writes against the production instance are ruled out. Until then
a refusal is handled by acceptance-7.

**Prior art, all `proceed`.** Established at the cited lines: the confirm route is already
wrapped with a one-field body (`NetworkPlantActionsClient.kt:190-200`), so acceptance-1's
client half tightens an existing test; `PlantDataChanges` is the existing signal for
cross-screen staleness, and a new snooze call has to emit it like confirm does; and the
plant page asks before irreversible writes or confirms at once
(`PlantDetailScreen.kt:952-953`), so hold-then-send is a third convention — chosen by the
user for this list and not a reason to align the other two.

## Risks

- acceptance-8 needs `core/network/` to tell "no open reminder" from any other failure.
  Today both are `ActionOutcome.Failed` with different text; the type has to grow, and the
  plant page shares it.
- An app killed by the system inside the five seconds may lose the action; the requirement
  artefact records this as best effort.
- Nothing in the tree has a scope that outlives a ViewModel. acceptance-5 needs one, and a
  write that outlives its screen is where a lost failure message comes from.
- The second clause of acceptance-1 is wire-level rather than user-visible. It is kept
  because it is the boundary to R-10: a confirm that starts carrying amounts has crossed it.

## Open questions

- Does the instance accept a snooze for an upcoming reminder? If not, upcoming entries
  should not offer the control.
