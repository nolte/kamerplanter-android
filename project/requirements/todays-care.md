# Requirements — See today's care across all plants and tick it off

<!--
Produced via the `requirements-elicit` skill, following
spec/project/requirements-elicitation/ (canonical spec resolved from the shared
claude-shared repo; not vendored in this project).
`c_d` is an uncertainty proxy (self-consistency-derived), not a calibrated
probability. A requirement is `confirmed` only after an explicit teach-back.

Elicited on 2026-12-27 for roadmap item R-9, which was queued the same day under a recorded
operator override because it had no artefact. This is that artefact.

Every endpoint claim below was read from the vendored schema
`core/network/openapi/openapi.json` (`apiVersion 1.0.0`). Behavioural claims about the
instance (the three urgency values and their order, no undo route) were read from
`nolte/kamerplanter@develop` as of 2026-12-27 (`e72dff0e5`) and are marked where used.
-->

## Bounded context

- **What:** a "Today" view in the app that gathers the open care reminders of every plant
  into one list — what is overdue, what is due today, and what comes next — and lets the
  user confirm or snooze each one from the list. The instance decides what is due and how
  urgent it is; the app renders that list and sends the two actions.
- **For whom:** the plant owner doing their round, phone in hand, who today has to open
  each flagged plant separately to confirm its care.
- **Out of scope:**
  - Tasks from task planning (`/tasks`, `REQ-006`). Only care reminders appear here.
  - Recording amounts, fertilisers, EC or pH when confirming — roadmap item R-10. The
    confirm route accepts those fields; this item sends none of them.
  - Notifications for due care — roadmap item R-11.
  - Reading or editing a plant's care profile, and its confirmation history.
  - A queue that retries actions made without a connection.
  - Changing the app's start destination, the care flag in the plant list, or the confirm
    action on the plant detail screen.

## Understanding KPI

- Thresholds: `τ_low = 0.4`, `τ_high = 0.8`, self-consistency `k = 2`, question budget = `8`
  (seven decision questions and one grouped teach-back were used)
- `U_gate = min_d c_d` over required dimensions = **0.8**
- Termination: `saturation`

### Gap matrix

| Dimension | Applicable | `c_d` | Uncertainty source | Evidence event |
|---|---|---|---|---|
| `functional` | yes | 0.9 | specification | Q1–Q7 answered; teach-back confirmed |
| `non_functional` | yes | 0.8 | interpretation | teach-back items 4 and 7; the rest follows the project's existing conventions rather than a stated wish |
| `constraints` | yes | 0.85 | interpretation | vendored schema read; Q4 (placement) |
| `domain_objects` | yes | 0.9 | interpretation | vendored schema (`CareDashboardEntryResponse`, `SnoozeRequest`); teach-back items 2 and 3 |
| `actors` | yes | 0.85 | interpretation | bounded context reflected in the teach-back, not contested |
| `acceptance_criteria` | yes | 0.8 | interpretation | each requirement below is observable; no criterion was phrased by the user |
| `edge_cases` | yes | 0.85 | specification | Q5 (mis-tap), Q7 (no connection); teach-back items 3, 4, 7, 8 |
| `scope_boundaries` | yes | 0.9 | specification | Q1, Q3; out-of-scope list confirmed in the teach-back |

Self-consistency was run on `functional` with two sketches — reminders only versus reminders
and tasks merged — which diverged on the data source and the action set; Q1 and Q3 settled
both.

## Requirements

### The view

- **R1** — The app SHALL offer a "Today" destination as a fourth entry in the bottom
  navigation bar, placed first; the app's start destination SHALL remain unchanged.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "Eigener Bereich, Start bleibt"; follow-up = "Heute an erster Stelle in der Leiste"
- **R2** — WHEN the Today view is opened, the app SHALL load the open care reminders from
  `GET /api/v1/t/{tenant_slug}/care-reminders/dashboard` and show only care reminders, no
  tasks.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q1 = "Nur Pflegeerinnerungen"
- **R3** — The app SHALL group the reminders into three sections — overdue, due today,
  upcoming — by the `urgency` the instance reports, and SHALL keep the instance's order
  within each section. The app SHALL NOT compute urgency from dates itself.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q2 = "Zusätzlich die nächsten Tage"; teach-back item 1
- **R4** — Each entry SHALL show the plant's name, its species where the instance supplies
  one, the kind of care, and the due date where there is one. It SHALL NOT show a photo.
  - _dimension_: `domain_objects` · _status_: `confirmed` · _source_: teach-back item 2
- **R5** — WHEN the user taps an entry outside its action controls, the app SHALL open
  that plant's detail screen.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: teach-back item 2
- **R6** — WHEN the instance reports a kind of care the app has no name for, the app SHALL
  show the entry under a neutral label rather than drop it.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 3
- **R7** — The app SHALL reload the list when the view is opened and when the user pulls
  to refresh.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: teach-back item 7

### Acting on a reminder

- **R8** — The user SHALL be able to confirm a reminder with a single tap on the entry's
  confirm control. The confirmation SHALL carry the reminder type only — no notes, amount,
  fertiliser, EC or pH.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q3 = "Bestätigen und zurückstellen"
- **R9** — The user SHALL be able to snooze a reminder; doing so SHALL open a short choice
  of 1, 3 or 7 days, sent as `snooze_days` to
  `POST /api/v1/care-reminders/plants/{plant_key}/snooze`.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "Kurze Auswahl"; teach-back item 6
- **R10** — WHEN the user confirms or snoozes a reminder, the app SHALL remove the entry
  from the list at once and offer "Undo" for about five seconds; it SHALL send the action
  to the instance only once that time has passed without an undo.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q5 = "Kurze Bedenkzeit mit Rückgängig"; teach-back items 4 and 5
- **R11** — WHEN the user chooses "Undo" within that time, the app SHALL restore the entry
  to its place and send nothing.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q5; teach-back item 5
- **R12** — WHEN the user leaves the view or the app while an action is still waiting, the
  app SHALL send the action rather than discard it.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 4

### When it does not work

- **R13** — WHEN a confirm or snooze does not reach the instance or is refused, the app
  SHALL put the entry back into the list and say that the action failed. It SHALL NOT
  retry in the background.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: Q7 = "Eintrag kommt zurück, mit Meldung"
- **R14** — WHEN the list cannot be loaded, the app SHALL show a message with a way to try
  again and SHALL NOT show a previously loaded list as if it were current.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 7
- **R15** — WHEN the instance reports no open reminders, the view SHALL say so explicitly.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 8
- **R16** — WHEN no instance is connected, the view SHALL say so and point to Settings.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 8

### What stays as it is

- **R17** — The care flag in the plant list and the confirm action on the plant detail
  screen SHALL keep their current behaviour.
  - _dimension_: `scope_boundaries` · _status_: `confirmed` · _source_: teach-back item 9

## Surviving assumptions / open risks

- **R12 against process death.** "Send rather than discard" holds when the user navigates
  away. Whether it must also hold when the system kills the app inside the five seconds
  was not asked; the plain reading is best effort.
  - _status_: `assumed`
- **A snoozed reminder's undo.** R10 delays the snooze like the confirm. That the instance
  has no route to take back either action was read from the backend source, not from the
  schema; if a later release adds one, R10 could send at once and undo on the server.
- **Upcoming horizon.** How many days ahead "upcoming" reaches is the instance's decision
  and was not inspected. If it reaches far, the third section may need a cap — a matter
  for a `revisit`, not decided here.
- **Non-functional conventions.** Accessibility, German and English strings, and surviving
  rotation and process death follow what the project already does on its other screens.
  The user stated no wish beyond R7; this cell sits exactly at `τ_high`.
- **Instances without care reminders.** Whether a light-mode or older instance can answer
  the dashboard route at all was not checked. The plant detail screen already reads the
  same route, so the app's existing handling there is the precedent.
  - _status_: `assumed`
- **Found by the consistency check of F-13 and F-14, confirmed by the user afterwards**
  (2026-12-27, "passt"): a held action is sent at once when a second entry is acted on
  (F-14 acceptance-6); a reminder the instance no longer has open reloads the list instead
  of being restored (F-14 acceptance-8); a reminder with an unknown urgency is listed in
  the last section (F-13 acceptance-5); a refused credential is its own state pointing to
  Settings (F-13 acceptance-8).
- **Reloading after a change elsewhere in the app** (F-13 acceptance-6, third clause) goes
  beyond R7 and was added from the consistency check without being put to the user.
  - _status_: `assumed`
- **Whether an upcoming reminder can be snoozed at all** is unestablished; it needs a test
  instance.
  - _status_: `assumed`
- **R1 supersedes an earlier requirement.** `app-shell-scaffold.md` records "exactly three
  top-level destinations". R1 is the later confirmed decision; the older artefact was not
  amended.
- **Stabilisation gate.** R-9 is `mvp: false`; the mission spec forbids it going `active`
  before the MVP is stabilised. This artefact lets the item reach `detail: fine`; it does
  not lift that gate. The operator's decision to build R-9 regardless is recorded in
  `project/roadmap.md`, as a deviation from the spec rather than an exception it provides.
