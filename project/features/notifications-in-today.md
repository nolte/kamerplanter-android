---
id: F-18
title: Learn of notifications in Today, and not be told there twice
status: draft
roadmap_item: R-11
sprint: null
created: 2026-12-31
ended: null
verifies_sprint_value: null
consistency_check:
  - performed_at: 2026-12-31
    agent_version: feature-consistency-reviewer@3f65a8a
    findings:
      - kind: drift
        target: project/requirements/android-notifications.md R14 (raised level after Today)
        resolution: proceed
      - kind: prior-art
        target: F-13 acceptance-6, core/network/.../PlantDataChanges.kt:18-20
        resolution: proceed
---

## Description

The "Today" view is where a user meets due care inside the app. It points out once that
notifications exist. While the user is looking at it, newly due care refreshes the list
instead of arriving as a notification about something already on the screen.

Decomposed from `project/requirements/android-notifications.md` (R5, R31).

## Acceptance criteria

- [ ] **acceptance-1** While notifications have never been switched on, "Today" shows a hint that leads to the switch.
- [ ] **acceptance-2** Once dismissed, or once notifications were switched on, the hint does not return.
- [ ] **acceptance-3** While "Today" is on the screen, a check that finds newly due care refreshes the list and posts no care notification; the same due date is not posted later either, except when an overdue watering is raised to its next level.
- [ ] **acceptance-4** While "Today" is on the screen, tasks, frost and general messages appear as notifications as usual.

## Test hooks

- **acceptance-1** — `TodayViewModelTest`; `TodayStatesTest` on the rendered hint — passing; emulator run on 2026-12-31
- **acceptance-2** — `TodayViewModelTest` after a dismissal and after switching on and off — passing
- **acceptance-3** — `CheckNotificationsTest` with the view visible, and a second check with it gone — passing; emulator run on 2026-12-31
- **acceptance-4** — `CheckNotificationsTest` with the view visible and a frost entry — passing; tasks seen on an emulator on 2026-12-31

## Consistency notes

**2026-12-31, first pass (`feature-consistency-reviewer@3f65a8a`).** No duplication.

**Raised watering — `proceed`, criterion reworded.** The draft ruled out any later care
notification, which contradicted R14.

**Reload signal — `proceed`.** `PlantDataChanges` already makes "Today" reload (F-13
acceptance-6). It was documented as firing after the app's own writes; the check becomes a
second sender and the comment changes with it.

## Risks

- Visibility has to follow the screen's lifecycle. A flag left on would swallow care messages.
- If the refresh fails, "Today" says so and offers a retry. The care counts as announced even so,
  because the user is in front of the view that names the failure.
