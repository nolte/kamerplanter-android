---
id: F-20
title: See a month of the garden at a glance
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
        target: F-13 acceptance-1, AppLaunchTest.kt:63 (four destinations)
        resolution: proceed
      - kind: drift
        target: F-20 acceptance-6 of the first draft (three rules in one criterion)
        resolution: proceed
      - kind: overlap
        target: F-21 acceptance-4 (Back keeps month and day)
        resolution: proceed
      - kind: prior-art
        target: feature/plants/.../today/TodayViewModel.kt:55-157, TodayScreen.kt:130-157
        resolution: proceed
---

## Description

"Today" says what is open now; it does not say what next week brings or where work piles up. A
"Calendar" tab shows a month as a grid, marks the days that hold something, and lists the
entries of the selected day beneath it.

The instance decides what is on the calendar. On which day an entry stands is F-23.

Decomposed from `project/requirements/calendar-view.md` (R1–R6, R18). That no offline copy is
kept (R18) carries no criterion: it is something the app does not do.

## Acceptance criteria

- [ ] **acceptance-1** The bottom bar carries a fifth destination, "Calendar", next to "Today", and the app still opens where it opened before.
- [ ] **acceptance-2** First opened, the view shows the current month as a grid with today selected, and beneath it the entries of the selected day.
- [ ] **acceptance-3** The user can go back and forth month by month without a limit.
- [ ] **acceptance-4** One control returns to today from any month.
- [ ] **acceptance-5** Every day with at least one visible entry is marked; a selected day without entries says so.
- [ ] **acceptance-6** A month that cannot be loaded shows a message with a way to try again and no earlier entries.
- [ ] **acceptance-7** No connected instance and a refused credential point to Settings and offer no retry.

## Test hooks

- **acceptance-1** — `AppLaunchTest` on the five tabs and the start destination (its four-tab test is renamed, and F-13's hook with it) — pending
- **acceptance-2** — `CalendarViewModelTest`; `CalendarScreenTest` on the rendered grid — pending
- **acceptance-3** — `CalendarViewModelTest` across a turn of the year; an answer for a month already left is dropped — pending
- **acceptance-4** — `CalendarScreenTest` — pending
- **acceptance-5** — `CalendarMonthTest`; `CalendarScreenTest` on marks and on what a screen reader says for a day — pending
- **acceptance-6** — `CalendarViewModelTest` with a failing client after a successful one — pending
- **acceptance-7** — `CalendarViewModelTest` with an unauthorised client and with no connection — pending

## Consistency notes

**2027-01-01, first pass (`feature-consistency-reviewer`).** No duplication. The first draft
also held the rules for where an entry stands, three of them in one criterion; they became F-23.

**Overlap with F-21 — `proceed`.** This feature says what the first opening shows, F-21 what
Back finds. R4 now separates the two: first opening shows today, every return keeps the place.

**Four destinations — `proceed`.** F-13 and `AppLaunchTest` speak of four. The newer requirement
wins, and both are brought along when the tab is added.

**Prior art — `proceed`.** Connection handling, states and message pages follow "Today". One
difference: changing the month has to cancel the load under way, where "Today" lets it finish.

**Generated client — `proceed`.** ADR 0001 rules out hand-maintained DTOs. The route is declared
by hand all the same, for the reason F-16 gives: one unreadable entry must not cost the answer.

## Risks

- The calendar shows less than "Today": care the instance has not made a task of is missing, and an overdue one stands on the day it was first due.
- Five destinations is the most the navigation bar takes. Long labels have to fit at large font sizes.
