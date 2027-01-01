---
id: F-16
title: See what the instance has to say as notifications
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
        target: spec/project/feature §Acceptance-criteria contract (bundled criteria; split into F-16 and F-19)
        resolution: proceed
      - kind: drift
        target: docs/en/adrs/0001-tech-stack.md (no hand-maintained DTOs)
        resolution: proceed
      - kind: prior-art
        target: core/network/.../PlantMapping.kt (hand-declared care routes)
        resolution: proceed
---

## Description

What the instance has to say appears as an Android notification: due care, overdue watering,
tasks, frost, and anything the app has no name for. The instance decides what is worth a
message; the app words it, sorts it into channels and keeps private things off a locked screen.
When a message appears, and how often, is F-19.

Decomposed from `project/requirements/android-notifications.md` (R2, R7–R12). R2's second half,
that the app does not decide on its own what is due, is a non-change and carries no criterion.

## Acceptance criteria

- [ ] **acceptance-1** Due care, overdue watering, due tasks, assigned tasks and frost warnings each appear as a notification in the app's own words, in German and in English.
- [ ] **acceptance-2** A kind the app does not know appears as a general message with the title and text the instance supplies.
- [ ] **acceptance-3** The instance's daily summary does not appear.
- [ ] **acceptance-4** Care, tasks, frost and general messages can be silenced separately in the system settings.
- [ ] **acceptance-5** Several notifications are bundled into one expandable group, and one check makes at most one sound.
- [ ] **acceptance-6** No notification pops up over another app.
- [ ] **acceptance-7** On a lock screen that hides sensitive content, a notification names its kind only.

## Test hooks

- **acceptance-1** — `NotificationPlannerTest` per kind; `NotificationPublisherTest` on the rendered words; `NetworkInboxClientTest` for the wire format — passing
- **acceptance-2** — `NotificationPlannerTest`; `NotificationPublisherTest` — passing
- **acceptance-3** — `NotificationPlannerTest` — passing
- **acceptance-4** — `NotificationPublisherTest` for the channels; device run with one channel blocked — test passing; blocked channel on a device pending
- **acceptance-5** — `NotificationPublisherTest` for the group; device run — passing; emulator run (API 37, throwaway `v0.6.1` instance) on 2026-12-31
- **acceptance-6** — `NotificationPublisherTest` for the importance; device run — test passing; device run pending
- **acceptance-7** — `NotificationPublisherTest` for the public version; device run on the lock screen — passing; emulator run (API 37, throwaway `v0.6.1` instance) on 2026-12-31

## Consistency notes

**2026-12-31, first pass (`feature-consistency-reviewer@3f65a8a`).** The first draft carried
F-19 as well, with nine criteria, several of them bundling checks. It was split along "what it
looks like" and "when it appears".

**ADR 0001 — `proceed`.** It asks for no hand-maintained DTOs. The inbox routes are declared by
hand all the same, for the reason the care dashboard is: one entry the build cannot read must
not cost the whole answer.

## Risks

- Android removes an app's notifications when the phone restarts and when the app is updated.
  An occasion is announced once, so they do not return. Care is still listed in "Today"; an open
  task or frost warning is then found only in the web interface. Seen on an emulator with an
  update on 2026-12-31. Accepted: the operator decided on 2027-01-01 that they are not shown
  again.
- A task lives only in the notification until R-13, and a frost warning beyond it: the calendar
  holds no frost. See the deviation in
  `project/notification-ledger.md`.
