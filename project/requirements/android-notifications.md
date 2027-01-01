# Requirements — Be notified on the phone when the instance has something to say

<!--
Produced via the `requirements-elicit` skill, following
spec/project/requirements-elicitation/ (canonical spec resolved from the shared
claude-shared repo; not vendored in this project).
`c_d` is an uncertainty proxy (self-consistency-derived), not a calibrated
probability. A requirement is `confirmed` only after an explicit teach-back.

Elicited on 2026-12-30 for roadmap item R-11, which named polling versus push as an open
decision that elicitation had to settle first. Q1 settled it: polling.

Endpoint claims were read from the vendored schema `core/network/openapi/openapi.json`
(`apiVersion 1.0.0`). Behavioural claims about the instance were read from
`nolte/kamerplanter@develop` as of 2026-12-30 (`182011a16`) and are marked where used.
Nothing was tried against a running instance.

The pre-merge review of 2026-12-30 found that the instance announces tasks on creation, that
its escalation ignores a snooze, and that it can add a daily summary. Three follow-up
questions (F1 to F3) settled these; they shaped R7, R14 and R28.

Revisited the same day to settle the open points (F4 to F10): R6, R16 and R28 were amended,
R29 to R34 added, and seven assumptions became requirements.
The review of that change added two new ones and the gap for recurring tasks. The operator
confirmed both the same day (F11); they are now part of R16 and R31.

A device trial the same day answered whether a background check reaches the home network;
the result is under "Surviving assumptions / open risks". R14 was reworded, not changed.

Revisited on 2026-12-31 before implementation. The backend announces every task on its due day
since `7c4e4d55d` (nolte/kamerplanter#3480), which no release contains yet; the affected
points below name both behaviours. R35 was added: the operator approved it with the
implementation plan of that day.

Revisited on 2027-01-01 after the run on the operator's Pixel 7a: R36 was added.
-->

## Bounded context

- **What:** the messages the instance puts into its notification inbox appear as native
  Android notifications while the app is closed. The app asks the instance for them at
  intervals. The instance decides what is worth a message; the app decides how it is shown,
  and lets the user confirm or postpone care straight from the notification.
- **For whom:** the plant owner who does not open the app every day and today learns of due
  care, a due task or a frost night only by looking.
- **Out of scope:**
  - Push delivery of any kind (UnifiedPush, Web Push, Firebase Cloud Messaging).
  - A message list or unread counter inside the app, like the bell in the web interface.
  - Changing the notification preferences stored on the instance (channels, quiet hours,
    escalation). The app reads the quiet hours and changes nothing.
  - More than one connected instance or tenant.
  - Home-screen widgets.
  - Changes to the backend.

## Understanding KPI

- Thresholds: `τ_low = 0.4`, `τ_high = 0.8`, self-consistency `k = 2`, question budget = `8`
  (nine decision questions and one grouped teach-back in three parts were used; the ninth
  went over budget to resolve a conflict between two earlier answers, and so did the three
  follow-ups F1–F3 that the pre-merge review made necessary; the revisit put six more, F4–F9,
  and two grouped teach-backs, F10 and F11)
- `U_gate = min_d c_d` over required dimensions = **0.8**
- Termination: `saturation`

### Gap matrix

| Dimension | Applicable | `c_d` | Uncertainty source | Evidence event |
|---|---|---|---|---|
| `functional` | yes | 0.9 | specification | Q1–Q8, F1, F5, F7 answered; teach-back confirmed |
| `non_functional` | yes | 0.8 | interpretation | Q5 (quiet hours); teach-back items 1, 10, 11, 12; F10 (last check shown) |
| `constraints` | yes | 0.8 | interpretation | Q1 (polling); vendored schema and backend source read, not observed running |
| `domain_objects` | yes | 0.85 | interpretation | vendored schema (`NotificationResponse`); backend source read; Q2; F3 (daily summary); teach-back item 3 |
| `actors` | yes | 0.85 | interpretation | teach-back item 6 (read-only role) |
| `acceptance_criteria` | yes | 0.8 | interpretation | each requirement below is observable; no criterion was phrased by the user |
| `edge_cases` | yes | 0.85 | specification | Q6 (swiping away); F2 (snooze against escalation); F4, F6, F8–F11; teach-back items 2–5, 7–9 |
| `scope_boundaries` | yes | 0.9 | specification | Q1, Q8; out-of-scope list confirmed in teach-back item 13 |

Self-consistency was run on `functional` with two sketches — showing the instance's inbox
versus deriving reminders on the phone from the care dashboard. They diverged on whether
tasks and frost are covered and on who decides what is worth a message; Q2 ("all kinds")
settled it in favour of the inbox.

The decision questions, for the traceability below: Q1 delivery path, Q2 kinds of message,
Q3 bundling, Q4 actions, Q5 quiet hours, Q6 swiping away, Q7 switching on, Q8 list in the
app. A ninth, on the tap target of tasks and frost, was put with the teach-back because Q2
and Q8 together had left those messages without a place in the app. The follow-ups: F1 when
to announce a task, F2 snooze against escalation, F3 the instance's daily summary. From the
revisit: F4 a task message read early, F5 tasks older than switching on, F6 whether a tap
marks as read, F7 care reported before it is due, F8 frost nights already past, F9 messages
while the app is open, F10 a teach-back on permission, quiet hours and the last check,
F11 a teach-back on care read early and care seen in "Today".

## Requirements

### Getting the messages

- **R1** — WHILE notifications are switched on and an instance is connected, the app SHALL
  ask that instance for new messages in the background about once an hour, also when the app
  is not open. The exact moment is left to Android.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q1 = "Regelmäßig abfragen"; teach-back item 1
- **R2** — The app SHALL take the messages from the inbox of the connected tenant,
  `GET /api/v1/t/{tenant_slug}/notifications`, and SHALL NOT decide on its own what is due.
  - _dimension_: `constraints` · _status_: `confirmed` · _source_: Q1; Q2 = "Alle Arten"
- **R3** — The app SHALL work without any service besides the connected instance, in
  particular without Google Play services and without a push distributor app.
  - _dimension_: `constraints` · _status_: `confirmed` · _source_: Q1; teach-back item 13

### Switching on

- **R4** — Notifications SHALL be off until the user switches them on in the app's settings.
  Switching on SHALL ask for Android's notification permission where Android requires one,
  and at no earlier moment.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q7 = "Schalter plus Hinweis"
- **R5** — WHILE notifications have never been switched on, the "Today" view SHALL show a
  hint that they exist, with a way to the switch. Once dismissed it SHALL NOT return.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q7 = "Schalter plus Hinweis"
- **R6** — WHEN notifications are switched on, unread messages already on the instance SHALL
  count as known and SHALL NOT be shown; only what arrives afterwards is. Tasks and care
  whose due day is still to come are not covered by this and follow R28.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 2; F5 = "Ja, am Fälligkeitstag"; F7
- **R32** — WHILE Android blocks the app's notifications, because the permission was refused
  or withdrawn, the switch SHALL say so and lead to the system settings. The app SHALL NOT
  ask for the permission again by itself.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: F10 item 1

- **R35** — WHEN a check does not reach the instance while Android withholds the local network
  permission, the app SHALL NOT treat the instance as merely unreachable (R25): the settings
  SHALL name the missing permission beside the switch, with a way to grant it.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: implementation plan approved 2026-12-31
- **R36** — WHEN a check does not reach the instance while Android restricts the app's data use
  in the background, the settings SHALL say so beside the switch and lead to the system
  setting that lifts it.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: operator, 2027-01-01, after the device run

### What is shown

- **R7** — The app SHALL show every kind of message the inbox holds: due care, overdue
  watering, due and assigned tasks, and frost warnings. A kind the app does not know SHALL be
  shown as a general message rather than dropped. The one exception is the instance's daily
  summary (`system.daily_summary`), which repeats care already announced and SHALL NOT be
  shown.
  - _dimension_: `domain_objects` · _status_: `confirmed` · _source_: Q2 = "Alle Arten"; F3 = "Nein, weglassen"
- **R28** — The app SHALL hold a due-task or care message back until the day named in its
  `data.due_date`, and announce it then if the task or the care is still open. WHEN the date
  moves, the new one counts. An assignment message SHALL be shown as soon as it is found.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: F1 = "Am Fälligkeitstag"; F5; F7 = "Bis zur Fälligkeit warten"
- **R30** — The app SHALL NOT show a frost warning for a night that has already passed.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: F8 = "Nein, weglassen"
- **R31** — WHILE the user is looking at the "Today" view, the app SHALL refresh its list
  instead of posting a notification for care. Everywhere else in the app, and for every other
  kind of message, notifications SHALL appear as usual. Care shown this way counts as
  announced (R13) and SHALL NOT be posted afterwards.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: F9 = "Nur in 'Heute' still"; F11 item 2
- **R8** — Care, tasks, frost and general messages SHALL each have their own Android
  notification channel, so the user can silence one in the system settings and keep the rest.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q2 = "Alle Arten"
- **R9** — Each message SHALL be a notification of its own. WHEN several are present, they
  SHALL be bundled into an expandable group, and messages arriving in one check SHALL make a
  sound at most once.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q3 = "Einzeln, gruppiert"
- **R10** — The app SHALL word the known kinds itself, in German and English. For an unknown
  kind it SHALL show the title and text the instance supplies.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: teach-back item 10
- **R11** — No notification SHALL pop up over another app, frost warnings and critical
  messages included.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: teach-back item 12
- **R12** — WHILE the phone is locked and Android is set to hide sensitive content, a
  notification SHALL name only its kind ("Care due") and no plant, task or place.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: teach-back item 11

### Once per occasion

- **R13** — The app SHALL announce each occasion once. For care, an occasion is one due date
  of one kind of care for one plant: two inbox entries about it SHALL give one notification,
  and the next due date SHALL be announced anew.
  - _dimension_: `domain_objects` · _status_: `confirmed` · _source_: teach-back item 3
- **R14** — WHEN the instance raises an overdue watering to its next level, the app SHALL
  announce it again and replace that plant's earlier watering notification, also if the
  earlier one was swiped away or the watering was already shown in "Today"; this is the
  exception to R13, R15 and the last sentence of R31. WHILE the user is looking at "Today",
  the app SHALL refresh the list instead, as R31 says. WHILE the watering is postponed
  through R22, the app SHALL hold the new level back until that day has passed.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: teach-back item 3; F2 = "Zurückstellen gewinnt"
- **R15** — WHEN the user swipes a notification away, it SHALL NOT come back for the same
  occasion, and the app SHALL NOT mark it as read or done on the instance.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q6 = "Nur auf dem Handy weg"
- **R16** — WHEN a check finds that an occasion has been read or dealt with elsewhere, the
  app SHALL remove its notification from the phone. Reading a task or care message before its
  due day does not count: WHILE the task or the care is open, R28 still applies.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q6 = "Nur auf dem Handy weg"; F4 = "Ja, erinnern"; F11 item 1

### Quiet hours

- **R17** — The app SHALL read the quiet hours from the user's preferences on the instance
  (`GET /api/v1/t/{tenant_slug}/notifications/preferences`), including their time zone and
  whether they are enabled. It SHALL show no new notification during them, frost warnings
  included.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: Q5 = "Ruhezeiten übernehmen"
- **R18** — WHEN quiet hours end, the app SHALL show at the next check what was held back and
  is still open.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q5 = "Ruhezeiten übernehmen"
- **R33** — WHEN the quiet hours cannot be read, the app SHALL use the last ones it knew, and
  22:00–07:00 Europe/Berlin, the instance's default, if it never knew any.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: F10 item 2

### Acting on a notification

- **R19** — WHEN the user taps a care notification, the app SHALL open that plant's detail
  screen.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4; tap-target question
- **R20** — WHEN the user taps any other notification, the app SHALL show the full text of
  that one message and, where it concerns a plant, a way to that plant. This view SHALL NOT
  list other messages.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: tap-target question = "Kleine Detailansicht"
- **R29** — WHEN the user taps a notification, the app SHALL NOT mark it as read on the
  instance.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: F6 = "Nein, nichts melden"
- **R21** — A care notification SHALL offer "Done", which records the care on the instance
  without opening the app. It SHALL take effect at once, with no undo.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "Erledigt und Später"; teach-back item 5
- **R22** — A care notification SHALL offer "Remind me tomorrow", which snoozes that care on
  the instance by one day. The app SHALL then remove the notification and announce the
  occasion again after that day if the care is still open.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "Erledigt und Später"; teach-back item 4
- **R23** — WHEN "Done" or "Remind me tomorrow" does not reach the instance or is refused,
  the app SHALL show the notification again with a note that it failed.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 5
- **R24** — WHERE the user's role in the tenant only permits reading, care notifications
  SHALL carry neither action.
  - _dimension_: `actors` · _status_: `confirmed` · _source_: teach-back item 6

### When it does not work

- **R25** — WHEN the instance cannot be reached, the app SHALL stay silent and catch up at
  the next successful check.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 7
- **R26** — WHEN the instance refuses the credential, the app SHALL stop checking and the
  settings SHALL name the reason beside the switch.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 8
- **R27** — WHEN the user disconnects the instance, the app SHALL stop checking and remove
  all its notifications.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 9
- **R34** — The settings SHALL show when the app last checked the instance successfully, so
  that a silent outage can be noticed.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: F10 item 3

## What the instance does that the design has to handle

Read from the backend source, not observed. Each point breaks a requirement above if the
obvious implementation is taken.

- **From `7c4e4d55d` on, a task is announced on its due day (R28).** The entry is written on
  that day (UTC), for every task with a due date: follow-ups of a series, workflow and cloned
  tasks and those the instance generates included. A task moved to a later day has its entry
  closed until then, and one read before its due day becomes unread on it. The next two points
  describe `v0.6.1` and older, which the app still has to handle; holding a message back until
  its due day is right for both.
- **There, a task is announced when it is created (R28).** The instance writes the due-task entry
  as soon as a task with a due date is created or edited, however far ahead, and does not
  raise it again on the day. Shown as it arrives, it would announce the task the user has
  just created and stay silent when it falls due.
- **There, some tasks never reach the inbox (R28).** The next occurrence of a recurring task is
  created without an entry, and so are tasks started from a workflow or cloned, which
  includes spreading a bed task over its plants, and the tank maintenance and substrate flush
  tasks the instance generates itself. This holds until someone edits the task.
  A task without a due date gets no due-task entry either, only an assignment message if
  someone is assigned. The request to switch an actuator by hand has neither, also when it is
  raised because Home Assistant cannot be reached.
- **Read is not done (R16, R28).** Reading an entry sets only `read_at`. `acted_at` is set by
  acting on it, dismissing it included, and by completing or skipping the task or removing
  its date. Up to `v0.6.1`, a reopened task keeps the stamp, and neither the due day nor a moved
  date makes a read task entry unread again; on `develop`, a reopened task's entry is unread
  again once it is due. A check that asks for unread entries only would miss an open task the
  user has already read about.
- **`v0.6.1` announces care too early (R28).** By its source, confirming a watering outside
  the inbox or through the morning entry makes the plant's entry unread at once for the next,
  future due date. Shown as it arrives, the next watering would follow right after "Done".
  Confirming through the plant's entry instead leaves it stamped read and acted while it
  already names the next due date. There, `acted_at` does not prove that the care named is
  done.
- **The instance's day is a UTC day (R21, R28).** On `develop`, confirming care through its
  inbox entry is refused before that day begins, which in Germany is one or two hours after
  local midnight.
  `v0.6.1` has no such refusal in its source.
- **An overdue level is an entry of its own (R14).** Its type is `care.watering.escalation`;
  it copies the reminder's `data`, adds `escalation_level`, and names the reminder in
  `parent_notification_key`. The reminder keeps its type and carries the same level.
- **A frost entry names one date (R30).** Its type is `frost_forecast_warning`; `weather.frost`
  is only reserved in the source. `data.expected_date` does not say whether the night
  before or after that date is meant. Counting the night as passed once the date is over is
  the safe reading.
- **Entries are reused (R13).** A plant's care entry keeps its `key` and `created_at` across
  due dates; `data.task_key` and `data.due_date` change. The `key` alone therefore cannot
  tell whether an occasion was already announced. The list is sorted by `created_at`, so a
  reused entry can also sit far behind the first page.
- **One care, two entries (R13, R16).** The morning run writes an entry of its own beside the
  plant's entry. Confirming through the plant's entry, or outside the inbox, leaves the
  morning entry unread. Confirming through the morning entry closes both on `develop`; on
  `v0.6.1` it leaves the plant's entry unread for the next due date. An app that reads only
  unread entries would therefore show finished care again.
- **Up to `v0.6.1`, snoozing leaves the inbox alone (R22).** The snooze route records the
  snooze but changes neither the entry nor the task, so the entry stays unread, and overdue
  watering keeps rising in level regardless. There the app has to hold the occasion back
  itself. Since `d79293b20` (nolte/kamerplanter#3481, in no release yet) the task and the
  plant's entry move to the new date and the overdue entries are closed.
- **The open care task settles the last two.** Both care entries are written from a task, and
  the instance keeps at most one open for a plant and a kind of care. The entry that names the
  task or its day is current, and so is the plant's own entry until someone acts on it: up to
  `v0.6.1` it stays on the old day when the task is moved. There, the kind of care stands only
  at the end of the task's name.
- **The dashboard alone does not settle them.** Up to `v0.6.1` it reckons with the plain
  watering interval where the task follows the growth phase, and it lists no line for kinds
  such as the climate check of the winter quarters that can still have a task. It counts only
  for care without an open task, where it takes snoozes into account.
- **On `v0.6.1`, a watering snoozed in the web interface keeps its notification (R16).** Its task
  stays on the old day there, so nothing tells the app reliably that it was postponed.
- **Quiet hours do not hold back the inbox (R17).** They only stop the instance's own
  delivery channels. An entry written at night is in the inbox at once.
- **Care comes about once a day.** The morning run is at 06:05 UTC, or by 06:25 UTC when weather
  data is in use; overdue watering is raised at 12:00 UTC. A daily task
  generation without a fixed time can announce due watering at another hour. Hourly checks
  add up to an hour of delay to that, plus whatever Android defers.

## Surviving assumptions / open risks

- **Away from home.** Many instances are reachable only in the home network. There, no
  message arrives while the user is out, and R25 keeps the app silent about it. This is the
  accepted price of Q1; push remains the possible follow-up.
- **Android may check less often.** Battery saving can stretch the hour considerably, and a
  force-stopped app does not check at all. R34 makes this visible but does not prevent it.
- **Reaching the home network in the background: it works.** Tried on 2026-12-30 on a Pixel 7a
  (Android 17, `targetSdk` 37) with a separate probe app: one-off WorkManager jobs that
  requested a page from a test server in the same Wi-Fi. With `ACCESS_LOCAL_NETWORK` granted
  they reached it from the background, and also when Android had to start the dead app for the
  job. Not covered: the app itself, a real instance, an hourly job.
- **The check is late while the phone sleeps.** In deep Doze a job that was already running
  reached neither the home network nor the internet, and a waiting one started only in a
  maintenance window. The trial opened that window by hand, so how far apart the windows are
  over a night is unknown. Battery saver held a job back as well. The hour in R1 is therefore
  a target, not a promise.
- **A missing local network permission looks like an unreachable instance.** Without the
  permission the connection did not fail at once but only after 7 to 8 seconds, mostly as a
  timeout, while the internet stayed reachable. Under R25 the app would stay silent for good.
  It has to look at the permission when a check does not reach the instance; R35 says what it
  then shows.
- **Restricted background data looks the same.** On the Pixel 7a every check in the background
  failed while the app's background data was switched off and a VPN was active, although the
  phone was on Wi-Fi and the open app reached the instance: Android counts such a VPN as
  metered. With background data allowed, the next check got through. R36 names it.
- **The vendored schema is behind the backend.** `act` takes a `task_key` there that makes
  "Done" safe to repeat; the vendored schema lacks it, as it lacks `acted_action_id`. The
  app declares the inbox routes by hand, as it does for care, and sends `task_key` regardless:
  an older instance ignores it. There a repeated "Done" is not safe, so nothing is retried.
- **Released instances may behave differently.** The schema is from release `v0.2.0`, the
  behaviour described above mostly from the newer `develop`. Beyond the early care entry
  covered by R28, what a released instance does differently was not checked; it needs a test
  instance.
- **Follow-up, workflow and cloned tasks wait for a release.** `7c4e4d55d` announces them;
  `v0.6.1` does not. R2 therefore stays as it is, and the app stays silent about them until the
  connected instance runs a release that contains the change.
- **Assigning a task to oneself.** The assignment message does not say who assigned it, so a
  task the user gives to themselves is announced at once too.
- **"Done" ahead of time.** A backend newer than `v0.6.1` refuses it through the inbox entry
  for care not due yet. R23 covers the refusal; whether it needs wording of its own was not asked.
- **Tasks and frost live only in the notification.** With no list in the app (Q8), such a
  message is found only in the web interface once swiped away. The Android notification spec
  asks that every notified event also be reachable in the app. The user chose this knowingly;
  R20 narrows the gap and R-13 (calendar) would close it for tasks.
- **Notification ledger.** One row per event, in [`../notification-ledger.md`](../notification-ledger.md).
- **Outcome.** R-11 cites O-3, which speaks of plants that need attention. Tasks and frost
  warnings reach beyond it; whether they need an outcome of their own is open.
- **Stabilisation gate.** R-11 is `mvp: false`; the mission spec forbids it going `active`
  before the MVP is stabilised. The operator decided on 2026-12-31 to build it regardless; the
  deviation is recorded in `project/roadmap.md`.
