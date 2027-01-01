---
id: F-21
title: Open a calendar entry and go to its plant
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
      - kind: overlap
        target: F-20 acceptance-2 (opened vs returned to)
        resolution: proceed
      - kind: drift
        target: core/network/openapi/openapi.json:4955 (end may be null)
        resolution: proceed
      - kind: prior-art
        target: core/notifications/.../CareWording.kt:29 asShortDate; app/.../MainActivity.kt plants route
        resolution: proceed
---

## Description

A row in the day list has room for a name and a kind. A tap shows the rest: what it is, when,
and what the instance says about it. Where the entry belongs to a plant, the details lead there.

Decomposed from `project/requirements/calendar-view.md` (R9–R14).

## Acceptance criteria

- [ ] **acceptance-1** Tapping an entry shows its title, description, category and time; an all-day entry shows its day and no time.
- [ ] **acceptance-2** The details of a growth phase name the day it ends, marked as expected while that day is still to come; where the instance gives no end, none is named.
- [ ] **acceptance-3** Where the instance names a plant, the details lead to its page; where it names none, no such way is offered.
- [ ] **acceptance-4** Back from the plant returns to the month and day left there.
- [ ] **acceptance-5** Each category carries the app's own name, in German and English, and its own colour, legible in both themes.
- [ ] **acceptance-6** An unknown category appears under its raw name in a neutral colour.
- [ ] **acceptance-7** Nothing in the view changes data on the instance.

## Test hooks

- **acceptance-1** — `CalendarScreenTest` with a timed and an all-day entry — pending
- **acceptance-2** — `CalendarScreenTest` with a finished phase, a running one and one without an end — pending
- **acceptance-3** — `CalendarScreenTest` with and without a plant — pending
- **acceptance-4** — a navigation test in `app/src/androidTest` — pending
- **acceptance-5** — `CalendarCategoryTest`; device run in both themes and languages — pending
- **acceptance-6** — `CalendarCategoryTest` — pending
- **acceptance-7** — `NetworkCalendarClientTest`: the client has one route, and it reads — pending

## Consistency notes

**2027-01-01, first pass (`feature-consistency-reviewer`).** No duplication.

**Overlap with F-20 — `proceed`.** F-20 covers the first opening, this feature the return; R4
draws the line.

**End of a phase — `proceed`, criterion extended.** The schema allows an entry without an end.

**Prior art — `proceed`.** Pushing `plants/<key>` gives Back for free, and `asShortDate` the
wording of a day. `careLabelRes` names kinds of reminder, not calendar categories.

## Risks

- The instance leaves the plant out on tasks, so the entries that most invite a tap lead nowhere until the backend fills `plant_key`.
- Titles come from the instance in English. Forecasts and waterings carry the plant's name separately and are worded by the app; a task's title is shown as it is.
