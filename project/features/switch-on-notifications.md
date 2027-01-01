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
  - performed_at: 2026-12-31
    agent_version: feature-consistency-reviewer@3f65a8a
    findings:
      - kind: overlap
        target: F-8 acceptance-4 to -6, F-9 acceptance-4, -5 ↔ F-15 acceptance-4, -7
        resolution: proceed
      - kind: drift
        target: feature/settings/.../SettingsScreen.kt:222-224 (permission judged by outcome)
        resolution: proceed
      - kind: prior-art
        target: app/build.gradle.kts:44-48 (NotificationPermission suppressed)
        resolution: proceed
---

## Description

A plant owner who does not open the app every day switches notifications on in the settings.
From then on the app asks the connected instance for new messages about once an hour, also
while it is closed. Because a check that fails in the background is invisible, the settings
say when the last one succeeded and, where the user can do something about it, why none does.

Decomposed from `project/requirements/android-notifications.md` (R1, R3, R4, R25–R27, R32,
R34 to R36). What the app shows for the messages it finds is F-16.

## Acceptance criteria

- [ ] **acceptance-1** Notifications are off after installation, and turning the switch on is the only thing that ever asks for Android's notification permission.
- [ ] **acceptance-2** With the switch on and an instance connected, the app checks the instance about once an hour, also after its process has ended and after a restart of the phone, on a phone without Google Play services too.
- [ ] **acceptance-3** The settings show when the last successful check was; an instance that cannot be reached produces no message, and the next successful check shows what was missed.
- [ ] **acceptance-4** When the instance refuses the credential, checking stops and the settings name the reason beside the switch, also where the refusal ended the connection; connecting again resumes it.
- [ ] **acceptance-5** While Android blocks the app's notifications, the settings say so beside the switch and lead to the system settings.
- [ ] **acceptance-6** When a check does not reach the instance and Android withholds the local network permission, the settings name the permission beside the switch, with a way to grant it.
- [ ] **acceptance-7** Disconnecting the instance, or connecting to another one, removes every notification of the old one; disconnecting also stops the checks.
- [ ] **acceptance-8** When a check does not reach the instance and Android restricts the app's background data, the settings say so beside the switch and lead to the app's data usage settings.

## Test hooks

- **acceptance-1** — `NotificationSettingsTest` for the default and the request; `NotificationControlTest` that nothing else asks — passing
- **acceptance-2** — `NotificationControlTest` for the scheduled work; device run on the Pixel 7a with the process dead (`for bound-service` in the log) and in Doze: late, not lost — unit test passing; dead process seen on an emulator (API 37) on 2026-12-31; Pixel 7a, Doze and a night of hourly checks pending
- **acceptance-3** — `CheckNotificationsTest` with an unreachable client, then a reachable one; `NotificationSettingsTest` — passing
- **acceptance-4** — `CheckNotificationsTest` with an unauthorised client, then a new connection, and with a refusal that clears the connection — passing
- **acceptance-5** — `NotificationSettingsTest` with the permission refused; device run with the permission revoked and with a blocked channel — test passing; denied permission seen on an emulator on 2026-12-31; blocked channel pending
- **acceptance-6** — `CheckNotificationsTest` with an unreachable client and the permission withheld; `NotificationSettingsTest` — passing; emulator run (API 37, throwaway `v0.6.1` instance) on 2026-12-31
- **acceptance-7** — `NotificationControlTest`: a connection that becomes null, and one that is replaced — passing; emulator run (API 37, throwaway `v0.6.1` instance) on 2026-12-31
- **acceptance-8** — `NotificationSettingsTest`, also against Android's own setting — passing (emulator, API 36, 2027-01-01)

## Consistency notes

**2026-12-31, first pass (`feature-consistency-reviewer@3f65a8a`).** No duplication.

**Overlap with F-8 and F-9 — `proceed`.** The same disconnect ends the session (F-8), the
connection (F-9) and the checks (here). Each feature asserts a result of its own, and none can
be accepted through another's criteria. A refused session refresh also clears the connection
(F-8 acceptance-4), which is why acceptance-4 asks for the reason to outlive it.

**Drift — `proceed`, criteria reworded.** The draft judged the local network permission by a
private address, which the settings screen deliberately does not do; acceptance-6 now follows
the outcome. Replacing a connection does not pass through a disconnect, so acceptance-7 names
it. The lint suppression `NotificationPermission` in `app/build.gradle.kts` goes with this
feature. R3 is asserted in acceptance-2.

## Risks

- Android defers background work. The hour is a target; in Doze a check can be hours late.
- Away from the home network a private instance is unreachable, and the app stays silent.
- Whether the local network permission is the cause cannot be told from the address: with
  split-horizon DNS a home instance looks public. The app therefore judges by the outcome.
