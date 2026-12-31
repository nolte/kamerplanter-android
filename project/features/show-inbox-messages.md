---
id: F-16
title: Be shown each message once, on the right day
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

What the instance has to say appears as an Android notification: due care, overdue watering,
tasks, frost, and anything the app has no name for. The instance decides what is worth a
message. The app decides when it is shown: not before the day it is about, not during the
user's quiet hours, and once per occasion, although the inbox reuses entries and sometimes
holds two for the same care.

Decomposed from `project/requirements/android-notifications.md` (R2, R6–R18, R28, R30, R33).

## Acceptance criteria

- [ ] **acceptance-1** Due care, overdue watering, due and assigned tasks and frost warnings each appear in German or English in the app's own words; an unknown kind appears with the instance's text, and the daily summary does not appear.
- [ ] **acceptance-2** A care or due-task message appears on the day it is due and not before, also when it was read earlier; an assignment appears at once, and a frost warning for a past night never does.
- [ ] **acceptance-3** Each occasion is announced once: two inbox entries for the same care give one notification, a swiped one does not return, and the next due date is announced anew.
- [ ] **acceptance-4** A watering raised to its next level is announced again and replaces that plant's earlier watering notification.
- [ ] **acceptance-5** Unread messages already on the instance when notifications are switched on are not shown, except care and tasks whose due day is still to come.
- [ ] **acceptance-6** A notification disappears once a check finds its occasion read or dealt with elsewhere.
- [ ] **acceptance-7** During the quiet hours stored on the instance nothing new appears; what is still open appears at the first check afterwards.
- [ ] **acceptance-8** Care, tasks, frost and general messages can be silenced separately in the system settings, several are bundled, one check makes at most one sound, and none pops up over another app.
- [ ] **acceptance-9** On a lock screen that hides sensitive content, a notification names its kind only.

## Test hooks

- **acceptance-1** — `NotificationPlannerTest` per kind; `NotificationTextTest` for both languages; `NetworkInboxClientTest` for the wire format — pending
- **acceptance-2** — `NotificationPlannerTest` around the due day, with read entries, a moved date and a past frost night — pending
- **acceptance-3** — `NotificationPlannerTest` with twin entries, a remembered occasion and a reused entry — pending
- **acceptance-4** — `NotificationPlannerTest` with rising levels, after a swipe — pending
- **acceptance-5** — `NotificationPlannerTest` on the first check — pending
- **acceptance-6** — `NotificationPlannerTest` with entries read, acted on, and gone — pending
- **acceptance-7** — `QuietHoursTest` across midnight and time zones; `NotificationPlannerTest` for holding back — pending
- **acceptance-8** — `NotificationPublisherTest` for channels, group and alert behaviour; device run — pending
- **acceptance-9** — `NotificationPublisherTest` for the public version; device run on the lock screen — pending

## Consistency notes

Not checked yet.

## Risks

- `v0.6.1` and the newer backend differ in when they write a task entry. The planner holds
  back by due date and must not depend on which one it talks to.
- The planner needs the care dashboard to tell open care from finished care. If that read
  fails, the check counts as failed rather than guessing.
