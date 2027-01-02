# Requirements — Change a plant's phase from the phone

<!--
Not elicited through the `requirements-elicit` interview. The operator asked on 2027-01-02 for
phase changes in the app "with as far as possible the same functions as the web UI", and
approved the plan of that day, which named the functions below. The web UI is therefore the
source of most requirements: `PhaseTransitionDialog.tsx`, `PhaseHistoryTable.tsx` and
`PlantInstanceDetailPage.tsx` in `nolte/kamerplanter@develop` (`d24b05a4b`), read together with
the backend's `phases` router and `phase_service.py`. No `U_gate` is given, because no
confidence was measured.

Covers the phase part of roadmap item R-12. Correcting a plant's details and removing it are
the other two parts and are not covered here.
-->

## Bounded context

- **What:** on a plant's page, see where the plant stands in its phases, move it to another
  one, correct a wrong one, and keep the history right. The instance decides what is in order;
  the app offers, sends and reports.
- **For whom:** the grower standing at the plant who sees that it has moved on.
- **Out of scope:**
  - Changing or undoing the phase of a whole planting run. The app has no view of runs.
  - Setting up phase sequences, and the climate and nutrient targets of a phase.
  - The timeline graphic of the web UI.
  - Ending or removing a plant.

## Requirements

### Seeing the phase

- **R1** — The page SHALL show the running phase with its start and the days spent in it, the
  phase that follows, and the day the harvest is expected from. What an instance does not
  report SHALL be left out.
- **R2** — The history SHALL show each phase with its start, end, duration and reason. A phase
  a planting run took back SHALL be marked as undone.
- **R3** — Phases of the instance's catalogue SHALL be named in German and English, worded as
  the web UI words them. A phase of the garden's own SHALL be shown under the name the instance
  gives it.

### Changing it

- **R4** — The user SHALL be able to choose the next phase from those of the species' phase
  sequence, each with its typical duration. Only for a species without a sequence SHALL its
  older growth phases be offered; a sequence that could not be read is an error with a retry.
- **R5** — The user MAY give a reason. Without one the app SHALL send `manual`, or `correction`
  for a correction, as the web UI does.
- **R6** — The user SHALL be able to mark the change as a correction, which also allows an
  earlier phase, and SHALL be told what that does.
- **R7** — Premature bolting SHALL be offered only out of a phase the species declares it for,
  with a warning that no way leads back. A plant that has bolted SHALL be offered no change.
- **R8** — A viewer, and a plant that has left the garden, SHALL be offered no change. An
  unknown role SHALL be offered it, as with the diary.
- **R9** — After a change the page, the plant list, "Today" and the calendar SHALL show the new
  state without being asked to.

### Keeping the history right

- **R10** — The user SHALL be able to change the start and the end of a phase.
- **R11** — A lead SHALL be able to delete an entry after being asked, and SHALL be told that
  deleting the running phase puts the plant back into the one before.
- **R12** — An undone entry SHALL offer neither.

### When it does not go through

- **R13** — WHEN an active planting run owns the plant, the app SHALL say so and lead to the
  run in the web UI.
- **R14** — WHEN the plant was changed in the meantime, the app SHALL load the current state
  and let the user choose again.
- **R15** — Any other refusal SHALL be shown in the instance's own words. The app SHALL NOT
  repeat a write on its own.

## Surviving assumptions

- **The web UI's address.** R13 takes it to be the address the app talks to. The standard
  deployment serves both from there; an app pointed at the bare backend port gets a dead link.
- **Older instances.** Premature bolting, the expected harvest, undone entries and the refusal
  of R13 are newer than release v0.6.1. There the app leaves them out, and a plant of a run can
  still be moved on its own.
- **Stabilisation gate.** R-12 is `mvp: false`; see the deviation recorded in the roadmap.
