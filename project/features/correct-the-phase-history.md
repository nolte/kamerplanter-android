---
id: F-25
title: Correct the phase history
status: draft
roadmap_item: R-12
sprint: null
created: 2027-01-02
ended: null
verifies_sprint_value: null
---

## Description

A phase change is often recorded a few days late. The grower puts the dates right, and a lead
removes an entry that should not be there.

Decomposed from `project/requirements/phase-change.md` (R2, R10–R12, R14, R15).

## Acceptance criteria

- [x] **acceptance-1** The start and the end of a phase can be changed; the running phase has no end to change.
- [x] **acceptance-2** Dates are shown and entered in the phone's time zone, and what was not changed is not sent.
- [x] **acceptance-3** Only a lead is offered deletion; it asks first and says what becomes of the running phase.
- [x] **acceptance-4** An entry that was undone offers neither.
- [x] **acceptance-5** A refusal stays where the change was made; a change made elsewhere in the meantime loads the current state.

## Test hooks

- **acceptance-1** — `NetworkPlantPhasesClientTest` on the request; `PhaseHistoryViewModelTest`
- **acceptance-2** — `PhaseHistoryViewModelTest` in a time zone behind the instance; `PhaseChangeOnPageTest` through the picker
- **acceptance-3** — `PlantDetailViewModelTest` on the role; `PhaseChangeOnPageTest` on the question
- **acceptance-4** — `PhaseChangeOnPageTest`
- **acceptance-5** — `PhaseHistoryViewModelTest`; `NetworkPlantPhasesClientTest`

## Risks

- Deleting the running phase moves the plant. The question before it says so.
