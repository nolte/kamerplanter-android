---
id: F-19
title: Be told once, and on the right day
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
        target: project/notification-ledger.md (frost is stale after its night)
        resolution: proceed
      - kind: overlap
        target: F-18 acceptance-3 ↔ F-19 acceptance-4 (a raised level after Today showed the watering)
        resolution: proceed
---

## Description

A message is only useful when it is about today and has not been said before. The instance
reuses inbox entries, sometimes holds two for the same care, and on older releases announces
care and tasks long before they are due. The app shows each occasion once, on its day, outside
the user's quiet hours, and takes it back when it has been dealt with elsewhere.

Decomposed from `project/requirements/android-notifications.md` (R6, R13–R18, R28, R30, R33).

## Acceptance criteria

- [ ] **acceptance-1** A care or due-task message appears on the day the care or the task is due and not before, if it is still open then, also when it was read earlier or its date was moved; an assignment appears at once.
- [ ] **acceptance-2** Each occasion is announced once: two inbox entries for the same care give one notification, and the next due date is announced anew.
- [ ] **acceptance-3** A swiped notification does not return for the same occasion, and the instance is told nothing about it.
- [ ] **acceptance-4** A watering raised to its next level replaces that plant's notification and is announced again, also after a swipe, but not while the user has postponed it.
- [ ] **acceptance-5** Unread messages already on the instance when notifications are switched on are not shown, except care and tasks whose due day is still to come.
- [ ] **acceptance-6** A notification disappears once a check finds its occasion read or dealt with elsewhere, and a frost warning once its night has passed; one for a past night is never shown.
- [ ] **acceptance-7** During the quiet hours stored on the instance, or 22:00 to 07:00 Berlin time if they were never known, nothing new appears; what is still open appears at the first check afterwards.

## Test hooks

- **acceptance-1** — `NotificationPlannerTest` around the due day, with read entries and a moved date — pending
- **acceptance-2** — `NotificationPlannerTest` with twin entries, a remembered occasion and a reused entry — pending
- **acceptance-3** — `NotificationPlannerTest`; `NetworkInboxClientTest`: the client has no read route — pending
- **acceptance-4** — `NotificationPlannerTest` with rising levels, after a swipe and while postponed — pending
- **acceptance-5** — `NotificationPlannerTest` on the first check — pending
- **acceptance-6** — `NotificationPlannerTest` with entries read, acted on and gone, and around the frost night — pending
- **acceptance-7** — `QuietHoursTest` across midnight and time zones; `NotificationPlannerTest`; `CheckNotificationsTest` for the last known hours — pending

## Consistency notes

**2026-12-31, first pass (`feature-consistency-reviewer@3f65a8a`).** Checked as part of F-16,
from which it was split; its criteria were completed with the points the review found missing:
"if still open" and a moved date (R28), nothing told on a swipe (R15), a level held back while
postponed (R14), the fallback quiet hours (R33), and frost removed after its night, which the
ledger already said.

## Risks

- `v0.6.1` and the newer backend differ in when they write a task entry. The app holds back by
  due date and must not depend on which one it talks to.
- The open care tasks, and the dashboard for care without one, tell open care from finished
  care. If either read fails, the check counts as failed rather than guessing.
