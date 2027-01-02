---
id: F-24
title: Move a plant to another phase
status: draft
roadmap_item: R-12
sprint: null
created: 2027-01-02
ended: null
verifies_sprint_value: null
---

## Description

The grower sees that a plant has moved on and records it where they stand, instead of
remembering to do it at the computer.

Decomposed from `project/requirements/phase-change.md` (R1–R9, R13–R15).

## Acceptance criteria

- [x] **acceptance-1** The page shows the running phase with its days, what follows and when the harvest is expected; what the instance does not report is left out.
- [x] **acceptance-2** The phases on offer are those of the species' sequence in its order; the older growth phases appear only where there is no sequence, never after a failed read.
- [x] **acceptance-3** A change carries the chosen phase, the reason and whether it is a correction, and goes to the connected tenant.
- [x] **acceptance-4** Premature bolting is offered only where the species declares it, with its warning; a bolted plant is offered no change.
- [x] **acceptance-5** A viewer and a removed plant are offered no change.
- [x] **acceptance-6** After a change the page shows the new phase without going blank, and the other views are told.
- [x] **acceptance-7** A refusal stays in the dialogue with the choice that was refused; for a plant of a run it leads to the run.

## Test hooks

- **acceptance-1** — `NetworkPlantPageClientTest` on the newer and the older answer; `PhaseChangeDialogTest` on the section
- **acceptance-2** — `NetworkPlantPhasesClientTest`
- **acceptance-3** — `NetworkPlantPhasesClientTest` on the request; `PhaseChangeViewModelTest` on the reason
- **acceptance-4** — `NetworkPlantPhasesClientTest`; `PhaseChangeDialogTest`
- **acceptance-5** — `PlantDetailViewModelTest`; `PhaseChangeOnPageTest`
- **acceptance-6** — `PlantDetailViewModelTest`; `PhaseChangeViewModelTest`
- **acceptance-7** — `PhaseChangeViewModelTest`; `PhaseChangeDialogTest`

## Risks

- A change cannot be taken back with one tap. The way back is a correction, or for a lead deleting the entry.
