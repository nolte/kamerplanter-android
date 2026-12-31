---
id: F-15
title: Switch notifications on and see that they work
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

A plant owner who does not open the app every day switches notifications on in the settings.
From then on the app asks the connected instance for new messages about once an hour, also
while it is closed. Because a check that fails in the background is invisible, the settings
say when the last one succeeded and, where the user can do something about it, why none does.

Decomposed from `project/requirements/android-notifications.md` (R1, R3, R4, R25–R27, R32,
R34, R35). What the app shows for the messages it finds is F-16.

## Acceptance criteria

- [ ] **acceptance-1** Notifications are off after installation, and nothing asks for Android's notification permission before the user turns the switch on.
- [ ] **acceptance-2** With the switch on and an instance connected, the app checks the instance about once an hour, also after its process has ended and after a restart of the phone.
- [ ] **acceptance-3** The settings show when the last successful check was.
- [ ] **acceptance-4** An instance that cannot be reached produces no message, and the next successful check shows what was missed.
- [ ] **acceptance-5** When the instance refuses the credential, checking stops and the settings name the reason beside the switch; connecting again resumes it.
- [ ] **acceptance-6** While Android blocks the app's notifications, or withholds the local network permission an instance at a private address needs, the settings say so beside the switch and lead to where it can be granted.
- [ ] **acceptance-7** Disconnecting the instance stops the checks and removes every notification of the app.

## Test hooks

- **acceptance-1** — `SettingsViewModelTest` for the default and `NotificationSettingsTest` on the rendered switch — pending
- **acceptance-2** — `CheckSchedulerTest` for the scheduled work; device run on the Pixel 7a with the process dead (`for bound-service` in the log) — pending
- **acceptance-3** — `CheckNotificationsTest` for the stored time; rendered in `NotificationSettingsTest` — pending
- **acceptance-4** — `CheckNotificationsTest` with an unreachable client, then a reachable one — pending
- **acceptance-5** — `CheckNotificationsTest` with an unauthorised client, then a new connection — pending
- **acceptance-6** — `NotificationHealthTest` for each blocked state; rendered in `NotificationSettingsTest` — pending
- **acceptance-7** — `CheckSchedulerTest`: a connection that becomes null cancels the work and the notifications — pending

## Consistency notes

Not checked yet.

## Risks

- Android defers background work. The hour is a target; in Doze a check can be hours late.
- Away from the home network a private instance is unreachable, and the app stays silent.
