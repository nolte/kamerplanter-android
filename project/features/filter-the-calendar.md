---
id: F-22
title: Hide what does not matter in the calendar
status: draft
roadmap_item: R-13
sprint: null
created: 2027-01-01
ended: null
verifies_sprint_value: null
consistency_check:
  - performed_at: 2027-01-01
    agent_version: feature-consistency-reviewer@unknown
    findings:
      - kind: prior-art
        target: feature/plants/.../PlantFilterBar.kt:109-121 (chip row)
        resolution: proceed
      - kind: prior-art
        target: core/connection/.../DataStoreConnectionStore.kt:24
        resolution: proceed
---

## Description

Most of a month is watering forecast. A user looking for the next repotting hides it with one
tap, and it stays hidden the next time.

Decomposed from `project/requirements/calendar-view.md` (R15–R17, R21).

## Acceptance criteria

- [x] **acceptance-1** The view offers one chip for each category present in the shown month and for each hidden one; at first nothing is hidden.
- [x] **acceptance-2** Hiding a category removes its entries from the day list and from the day marks; showing it brings both back.
- [x] **acceptance-3** The selection survives changing the month, restarting the app and connecting to another instance.
- [x] **acceptance-4** A day or month that is empty only because of the filter says so, rather than that there is nothing.

## Test hooks

- **acceptance-1** — `CalendarViewModelTest` with a hidden category absent from the month; `CalendarMonthTest` with an unknown one and for their order; `CalendarScreenTest` on the chips — passing
- **acceptance-2** — `CalendarViewModelTest` and `CalendarMonthTest` on rows and marked days — passing
- **acceptance-3** — `CalendarFilterStoreTest` across restarts on a real file; `CalendarViewModelTest` for another month and another instance — passing
- **acceptance-4** — `CalendarMonthTest` on which days are empty by the filter; `CalendarScreenTest` on the three messages — passing

## Consistency notes

**2027-01-01, first pass (`feature-consistency-reviewer`).** No overlap or duplication.

**Another instance — settled.** Categories mean the same everywhere, so the selection stays.

**Prior art — `proceed`.** The chip row of the plant list and the DataStore file of the
connection serve as patterns; the chip itself is private there and is widened, not copied.

## Risks

- A forgotten filter makes the calendar look empty. Hidden categories keep their chip for that reason.
