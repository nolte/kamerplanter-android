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
  performed_at: null
  findings: []
---

## Description

The "Today" view is where a user meets due care inside the app. It points out once that
notifications exist. While the user is looking at it, newly due care refreshes the list
instead of arriving as a notification about something already on the screen.

Decomposed from `project/requirements/android-notifications.md` (R5, R31).

## Acceptance criteria

- [ ] **acceptance-1** While notifications have never been switched on, "Today" shows a hint that leads to the switch.
- [ ] **acceptance-2** Once dismissed, or once notifications were switched on, the hint does not return.
- [ ] **acceptance-3** While "Today" is on the screen, a check that finds newly due care refreshes the list and posts no care notification, then or later.
- [ ] **acceptance-4** While "Today" is on the screen, tasks, frost and general messages appear as notifications as usual.

## Test hooks

- **acceptance-1** — `TodayViewModelTest`; `TodayStatesTest` on the rendered hint — pending
- **acceptance-2** — `TodayViewModelTest` after a dismissal and after switching on and off — pending
- **acceptance-3** — `CheckNotificationsTest` with the view visible, and a second check with it gone — pending
- **acceptance-4** — `CheckNotificationsTest` with the view visible and a frost entry — pending

## Consistency notes

Not checked yet.

## Risks

- Visibility has to follow the screen's lifecycle. A flag left on would swallow care messages.
