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
  follow-ups F1–F3 that the pre-merge review made necessary)
- `U_gate = min_d c_d` over required dimensions = **0.8**
- Termination: `saturation`

### Gap matrix

| Dimension | Applicable | `c_d` | Uncertainty source | Evidence event |
|---|---|---|---|---|
| `functional` | yes | 0.9 | specification | Q1–Q8 and F1 answered; teach-back confirmed |
| `non_functional` | yes | 0.8 | interpretation | Q5 (quiet hours); teach-back items 1, 10, 11, 12 |
| `constraints` | yes | 0.8 | interpretation | Q1 (polling); vendored schema and backend source read, not observed running |
| `domain_objects` | yes | 0.85 | interpretation | vendored schema (`NotificationResponse`); backend source read; Q2; F3 (daily summary); teach-back item 3 |
| `actors` | yes | 0.85 | interpretation | teach-back item 6 (read-only role) |
| `acceptance_criteria` | yes | 0.8 | interpretation | each requirement below is observable; no criterion was phrased by the user |
| `edge_cases` | yes | 0.85 | specification | Q6 (swiping away); F2 (snooze against escalation); teach-back items 2–5, 7–9 |
| `scope_boundaries` | yes | 0.9 | specification | Q1, Q8; out-of-scope list confirmed in teach-back item 13 |

Self-consistency was run on `functional` with two sketches — showing the instance's inbox
versus deriving reminders on the phone from the care dashboard. They diverged on whether
tasks and frost are covered and on who decides what is worth a message; Q2 ("all kinds")
settled it in favour of the inbox.

The decision questions, for the traceability below: Q1 delivery path, Q2 kinds of message,
Q3 bundling, Q4 actions, Q5 quiet hours, Q6 swiping away, Q7 switching on, Q8 list in the
app. A ninth, on the tap target of tasks and frost, was put with the teach-back because Q2
and Q8 together had left those messages without a place in the app. The follow-ups: F1 when
to announce a task, F2 snooze against escalation, F3 the instance's daily summary.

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
  count as known and SHALL NOT be shown; only what arrives afterwards is. For tasks whose
  day is still to come see the open risks.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 2

### What is shown

- **R7** — The app SHALL show every kind of message the inbox holds: due care, overdue
  watering, due and assigned tasks, and frost warnings. A kind the app does not know SHALL be
  shown as a general message rather than dropped. The one exception is the instance's daily
  summary (`system.daily_summary`), which repeats care already announced and SHALL NOT be
  shown.
  - _dimension_: `domain_objects` · _status_: `confirmed` · _source_: Q2 = "Alle Arten"; F3 = "Nein, weglassen"
- **R28** — The app SHALL hold a due-task message back until the day named in its
  `data.due_date`, and announce it then if it is still open. An assignment message
  SHALL be shown as soon as it is found.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: F1 = "Am Fälligkeitstag"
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
  earlier one was swiped away; this is the exception to R13 and R15. WHILE the watering is
  postponed through R22, the app SHALL hold the new level back until that day has passed.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: teach-back item 3; F2 = "Zurückstellen gewinnt"
- **R15** — WHEN the user swipes a notification away, it SHALL NOT come back for the same
  occasion, and the app SHALL NOT mark it as read or done on the instance.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q6 = "Nur auf dem Handy weg"
- **R16** — WHEN a check finds that an occasion has been read or dealt with elsewhere, the
  app SHALL remove its notification from the phone.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q6 = "Nur auf dem Handy weg"

### Quiet hours

- **R17** — The app SHALL read the quiet hours from the user's preferences on the instance
  (`GET /api/v1/t/{tenant_slug}/notifications/preferences`), including their time zone and
  whether they are enabled. It SHALL show no new notification during them, frost warnings
  included.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: Q5 = "Ruhezeiten übernehmen"
- **R18** — WHEN quiet hours end, the app SHALL show at the next check what was held back and
  is still open.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q5 = "Ruhezeiten übernehmen"

### Acting on a notification

- **R19** — WHEN the user taps a care notification, the app SHALL open that plant's detail
  screen.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4; tap-target question
- **R20** — WHEN the user taps any other notification, the app SHALL show the full text of
  that one message and, where it concerns a plant, a way to that plant. This view SHALL NOT
  list other messages.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: tap-target question = "Kleine Detailansicht"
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

## What the instance does that the design has to handle

Read from the backend source, not observed. Each point breaks a requirement above if the
obvious implementation is taken.

- **A task is announced when it is created (R28).** The instance writes the due-task entry
  as soon as a task with a due date is created or edited, however far ahead, and does not
  raise it again on the day. Shown as it arrives, it would announce the task the user has
  just created and stay silent when it falls due.
- **Entries are reused (R13).** A plant's care entry keeps its `key` and `created_at` across
  due dates; `data.task_key` and `data.due_date` change. The `key` alone therefore cannot
  tell whether an occasion was already announced. The list is sorted by `created_at`, so a
  reused entry can also sit far behind the first page.
- **One care, two entries (R13, R16).** The morning run writes an entry of its own beside the
  plant's entry. Confirming through the plant's entry, or outside the inbox, leaves the
  morning entry unread; confirming through the morning entry closes both. An app that reads
  only unread entries would therefore show finished care again.
- **Snoozing leaves the inbox alone (R22).** The snooze route records the snooze but changes
  neither the entry nor the task, so the entry stays unread, and overdue watering keeps
  rising in level regardless. The app has to hold the occasion back itself.
- **A way to settle the last two.** The care dashboard the "Today" tab already reads takes
  snoozes into account. Checking care entries against it before showing them is a candidate.
  A snoozed reminder stays listed there as upcoming, so its urgency counts, not its
  presence; and where rain has deferred a watering, that date overrides the snooze.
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
  force-stopped app does not check at all. Whether the app should show when it last checked
  was not asked.
- **Reaching the home network in the background.** The app holds `ACCESS_LOCAL_NETWORK` for
  private addresses. That the grant also serves a background check has to be tried on a
  device before anything is built on R1.
- **The vendored schema is behind the backend.** `act` takes a `task_key` there that makes
  "Done" safe to repeat; the vendored schema lacks it, as it lacks `acted_action_id`. The
  schema should be refreshed first, which needs a release newer than `v0.6.1`: the latest
  published one has neither.
- **Released instances may behave differently.** The schema is from release `v0.2.0`, the
  behaviour described above from the newer `develop`. In `v0.6.1`, by its source, confirming
  a watering outside the inbox or through the morning entry makes the plant's entry unread
  at once for the next, future due date. Without a counterpart to R28 for care, the app
  could announce the next watering right after "Done".
  Holding care back until its due date as well is the plain remedy; whether to require a
  minimum instance version instead is open.
  - _status_: `assumed`
- **Tasks already there when switching on.** R6 counts existing messages as known. That a
  task due only later is nevertheless announced on its day, and that a task moved to a new
  date is announced on that date, is the consistent reading of R28, not a stated wish. For
  the first, R6 needs an exception once the user confirms it.
  - _status_: `assumed`
- **A task message read before its day.** Reading it in the web interface when the task is
  created marks it read, and the instance does not undo that on the due day or when the date
  moves. Whether R16 then keeps the phone silent or R28 still announces the open task was
  not asked. An app that polls unread entries only would lose the reminder.
- **Assigning a task to oneself.** The assignment message does not say who assigned it, so a
  task the user gives to themselves is announced at once too.
- **New dependency.** Checking in the background calls for WorkManager, which ADR 0001 does
  not list. It should be recorded there when R-11 is built.
- **"Done" ahead of time.** The instance refuses to confirm care that is not due yet. R23
  covers the refusal; whether it needs wording of its own was not asked.
- **A tap does not mark as read.** R15 settles this for swiping. That tapping leaves the
  instance's unread count alone too is the consistent reading, not a stated wish.
  - _status_: `assumed`
- **Messages that have run out.** A frost warning for a night already past, found after days
  without a connection, is not shown. R25 says "catch up" and does not address this.
  - _status_: `assumed`
- **Permission refused or withdrawn.** The switch then shows that Android blocks
  notifications and offers a way to the system settings; the app does not ask repeatedly.
  - _status_: `assumed`
- **While the app is open.** Whether a notification still appears when the user is already
  looking at "Today" was not asked. The portfolio's Android notification spec calls it a
  defect.
  - _status_: `assumed`
- **Quiet hours cannot be read.** The app uses the last ones it knew, and 22:00–07:00
  Europe/Berlin (the instance's default) if it never knew any.
  - _status_: `assumed`
- **Tasks and frost live only in the notification.** With no list in the app (Q8), such a
  message is found only in the web interface once swiped away. The Android notification spec
  asks that every notified event also be reachable in the app. The user chose this knowingly;
  R20 narrows the gap and R-13 (calendar) would close it for tasks.
- **Notification ledger.** That same spec requires `project/notification-ledger.md`, one row
  per event, before implementation. It does not exist yet.
- **Outcome.** R-11 cites O-3, which speaks of plants that need attention. Tasks and frost
  warnings reach beyond it; whether they need an outcome of their own is open.
- **Stabilisation gate.** R-11 is `mvp: false`; the mission spec forbids it going `active`
  before the MVP is stabilised. This artefact lets the item reach `detail: fine`; it does
  not lift that gate.
