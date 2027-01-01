---
id: F-23
title: Find each calendar entry on the day it belongs to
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
      - kind: drift
        target: project/requirements/calendar-view.md R7 and R19 (past entries)
        resolution: proceed
      - kind: prior-art
        target: feature/plants/.../PlantDetailScreen.kt:1609 asLocalCalendarDay
        resolution: proceed
---

## Description

A calendar is only worth looking at if its marks mean something. The instance reports phases
that last for months and waterings it would have expected in the past; shown as they come, they
fill every day. This feature places each entry on the one day it is about.

Decomposed from `project/requirements/calendar-view.md` (R7–R9, R19, R20).

## Acceptance criteria

- [x] **acceptance-1** An all-day entry stands on the same day in every time zone; a timed one on the phone's day, also at the first and last day of a month.
- [x] **acceptance-2** Within a day, all-day entries come first and the others follow by time.
- [x] **acceptance-3** A growth phase stands only on the day it begins, and one that begins after today is marked as expected.
- [x] **acceptance-4** Waterings forecast for days before today are neither listed nor marked.
- [x] **acceptance-5** Several forecast waterings on one day share a row that names their number and unfolds.
- [x] **acceptance-6** Other past entries are listed, visually subdued.
- [x] **acceptance-7** An entry without a start is left out, and the rest of the month is shown.

## Test hooks

- **acceptance-1** — `CalendarMonthTest` in Honolulu, Berlin and Auckland; `NetworkCalendarClientTest` for the window of one day more on each side — passing
- **acceptance-2** — `CalendarMonthTest` — passing
- **acceptance-3** — `CalendarMonthTest` with a phase that began before the month, in it, and after today — passing
- **acceptance-4** — `CalendarMonthTest` around today — passing
- **acceptance-5** — `CalendarMonthTest`; `CalendarScreenTest` on the unfolding row — passing
- **acceptance-6** — `CalendarScreenTest` (`pastEntriesAreSubduedAgainstTodays`) — passing
- **acceptance-7** — `NetworkCalendarClientTest` with an entry without a start and with an unreadable one — passing

## Consistency notes

**2027-01-01, first pass (`feature-consistency-reviewer`).** Split from F-20 on its finding.

**Past entries — `proceed`.** R7 and R19 contradicted each other; R7 now names the exception.

**Prior art — `proceed`.** `asLocalCalendarDay` converts to the phone's zone. That is right for a
timed entry and wrong for an all-day one.

## Risks

- The instance does not say whether a task is done. A past task is listed without a word on that.
- Its `status` on a phase says "projected" even for one that began months ago; only the date counts.
