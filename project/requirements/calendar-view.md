# Requirements — See what is coming up in a calendar

<!--
Produced via the `requirements-elicit` skill, following
spec/project/requirements-elicitation/ (canonical spec resolved from the shared
claude-shared repo; not vendored in this project).
`c_d` is an uncertainty proxy (self-consistency-derived), not a calibrated
probability. A requirement is `confirmed` only after an explicit teach-back.

Elicited on 2026-12-28. It began as a survey of four ways to bring the instance's dates onto
the phone — an in-app view, an iCal feed subscription, writing to the device calendar, and
single-event export. The user chose the in-app view; the other three are out of scope
below. Roadmap item R-13 was queued the same day and rests on this artefact.

Every endpoint claim below was read from the vendored schema
`core/network/openapi/openapi.json` (`apiVersion 1.0.0`). Behavioural claims about the
instance (the eleven categories and the five sources the calendar draws on) were read from
`nolte/kamerplanter@develop` as of 2026-12-28 (`f9a26f537`) and are marked where used.
Nothing had been tried against a running instance by then.

Revised on 2027-01-01 after reading six date windows from a running instance (read-only) and
the backend's calendar engine at `develop`. The operator confirmed R9 (reworded), R19, R20
and R21 that day. R8 was made precise for all-day entries; the assumptions it settled are
marked below.
-->

## Bounded context

- **What:** a "Calendar" view in the app that shows what the instance's calendar holds —
  tasks, phase transitions, tank maintenance, waterings done and forecast — as a month
  grid with the selected day's entries beneath it. The instance decides what is on the
  calendar; the app renders it and changes nothing.
- **For whom:** the plant owner who wants to plan ahead ("what is due this week and next")
  and to see how a stretch of time is filled ("when does it pile up"), which the "Today"
  tab does not answer because it lists open care reminders only.
- **Out of scope:**
  - Completing, skipping, starting, creating or editing tasks. The calendar is read-only.
  - iCal feeds (`/calendar/feeds`) and handing a feed URL to another app.
  - Writing entries into the device calendar, and exporting a single entry to it.
  - The sowing calendar (`/calendar/sowing`) and the season overview
    (`/calendar/season-overview`).
  - Notifications for upcoming entries — roadmap item R-11.
  - Filtering by site or location.
  - An offline copy of the calendar.
  - Any change to the "Today" tab.

## Understanding KPI

- Thresholds: `τ_low = 0.4`, `τ_high = 0.8`, self-consistency `k = 2`, question budget = `8`
  (seven decision questions and one grouped teach-back were used)
- `U_gate = min_d c_d` over required dimensions = **0.8**
- Termination: `saturation`

### Gap matrix

| Dimension | Applicable | `c_d` | Uncertainty source | Evidence event |
|---|---|---|---|---|
| `functional` | yes | 0.9 | specification | Q1–Q7 answered; teach-back confirmed |
| `non_functional` | yes | 0.8 | interpretation | teach-back items 7 and 10; the rest follows the project's existing conventions rather than a stated wish |
| `constraints` | yes | 0.85 | interpretation | vendored schema read; Q5 (placement) |
| `domain_objects` | yes | 0.85 | interpretation | vendored schema (`CalendarEventSchema`); backend enum read; teach-back items 3, 8, 10; operator decision 2027-01-01 (R9) |
| `actors` | yes | 0.85 | interpretation | bounded context reflected in the teach-back, not contested |
| `acceptance_criteria` | yes | 0.8 | interpretation | each requirement below is observable; no criterion was phrased by the user |
| `edge_cases` | yes | 0.8 | specification | Q6 (past entries); teach-back items 7–10, put as assumptions and confirmed as a group; item 9 replaced on 2027-01-01 |
| `scope_boundaries` | yes | 0.9 | specification | Q3 (read-only); out-of-scope list confirmed in teach-back item 11 |

Self-consistency was run on `functional` with two sketches — a forward-running agenda list
versus a month grid with a day list — which diverged on the primary layout and on how far
back the view reaches; Q2 and Q6 settled both.

## Requirements

### The view

- **R1** — The app SHALL offer a "Calendar" destination as a fifth entry in the bottom
  navigation bar.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q5 = "A" (own fifth tab)
- **R2** — The Calendar view SHALL show a month grid with, beneath it, the entries of the
  selected day.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q1 = "Vorausplanung als auch Überblick"; Q2 = "A"
- **R3** — The month grid SHALL mark every day that has at least one visible entry.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q2 = "A"
- **R4** — WHEN the Calendar view is opened for the first time since the app was started, it
  SHALL show the current month with today selected. Coming back to it, from a plant or from
  another tab, SHALL find the month and day left there.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "C"; teach-back item 6.
    The second sentence follows the other tabs, which keep their state.
- **R5** — The user SHALL be able to move month by month in both directions without a
  limit, and SHALL be able to return to today with one control.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "C"
- **R6** — The app SHALL load the entries of the shown month from
  `GET /api/v1/t/{tenant_slug}/calendar/events` with a `start`/`end` window that covers at
  least that month.
  - _dimension_: `constraints` · _status_: `confirmed` · _source_: teach-back item 1
- **R7** — Entries that lie in the past, except watering forecasts (R19), SHALL be shown, visually subdued against today's
  and coming ones.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "C"

### An entry

- **R8** — A timed entry SHALL be placed on the day it falls on in the phone's time zone.
  An all-day entry SHALL be placed on the UTC date the instance gives it, whatever the
  phone's time zone: a task is stored at midnight UTC, and converting it would move it to
  the day before anywhere west of Greenwich. Within a day, all-day entries SHALL come first
  and timed entries follow in order of time.
  - _dimension_: `domain_objects` · _status_: `confirmed` · _source_: teach-back item 8
- **R9** — A growth phase SHALL appear on the day it begins and on no other, and its details
  SHALL name the day it ends. A phase that has not begun yet SHALL be marked as expected.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: operator decision
    2027-01-01; replaces teach-back item 9 ("on each day of its span"). Phases are the only
    entries with an end, and they run for months: shown on every day, they marked all 31
    days of a month and R3 said nothing.
- **R10** — WHEN the user taps an entry, the app SHALL show its title, description,
  category and time.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q3 = "A"
- **R11** — WHEN an entry carries a `plant_key`, its details SHALL offer a way to that
  plant's detail screen.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q3 = "A"
- **R12** — The Calendar view SHALL NOT offer any action that changes data on the instance.
  - _dimension_: `scope_boundaries` · _status_: `confirmed` · _source_: Q3 = "A"
- **R13** — The app SHALL name each category itself, in German and English, and SHALL use
  its own colours, legible in the light and the dark theme, rather than the `color` the
  instance supplies.
  - _dimension_: `non_functional` · _status_: `confirmed` · _source_: teach-back item 10
- **R14** — WHEN the instance reports a category the app has no name for, the app SHALL
  show the entry in a neutral colour under the category's raw name rather than drop it.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 10

- **R19** — A watering forecast for a day before today SHALL NOT be shown and SHALL NOT count
  towards the day marks of R3. Waterings that took place are shown (R7).
  - _dimension_: `functional` · _status_: `confirmed` · _source_: operator decision
    2027-01-01. The instance also computes the forecast for days gone by, whether or not
    anyone watered.
- **R20** — WHEN a day has more than one watering forecast, the day list SHALL gather them in
  one row that names their number and unfolds.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: operator decision 2027-01-01

### Filtering

- **R15** — The Calendar view SHALL offer one filter chip per category (which ones: R21); all categories
  SHALL be visible until the user hides one.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "B"
- **R16** — WHEN the user hides a category, its entries SHALL disappear from the day list
  and stop counting towards the day marks of R3.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "B"; teach-back item 4
- **R17** — The app SHALL keep the filter selection across restarts of the app until the
  user changes it.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q7 = "A"

- **R21** — The chips SHALL be those of the categories present in the shown month, plus those
  the user has hidden, so that a hidden category can always be brought back. An unknown
  category (R14) gets a chip like any other.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: operator decision 2027-01-01

### When it does not work

- **R18** — WHEN a month cannot be loaded, the view SHALL show a message with a way to try
  again and SHALL NOT show entries loaded earlier as if they were current. The app SHALL
  NOT keep an offline copy.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 7

## Surviving assumptions / open risks

- **What the instance delivers.** Seen on 2027-01-01 in September, December, January and
  February: 30 to 43 entries a month, at most six on a day, answered in about 0.1 s. Four of the five
  sources occurred; tank maintenance did not.
  - Care tasks arrive as `custom`, and a watering that took place as `feeding`, fertiliser or
    not. The app's names for the two (R13) have to fit that.
  - Titles are the instance's and English ("…: Watering", "… — pest_check").
  - A phase's `status` is no help in telling what is expected: two that began in August were
    still `projected`. R9 goes by the date instead.
- **The edge of a month.** Settled. The window is inclusive and in UTC, and a phase that
  merely overlaps it is returned. One day more on each side covers every time zone.
- **A task's state is unknown.** The instance returns done, skipped and open tasks alike and
  does not say which is which. The app cannot show it and must not suggest it.
- **A task does not lead to its plant.** The instance leaves `plant_key` empty on tasks,
  although the task itself names its plant (`entity_key`). R11 therefore has no effect on them
  until the backend fills it.
- **Care reminders on the calendar.** Settled: only as far as the instance made tasks of them,
  and on the day they were first due. On that day "Today" listed 19 overdue reminders, while
  the calendar had two care tasks between December and that day.
- **No connection and refused credential.** Teach-back item 7 named the failed load only.
  That a missing instance and a refused credential point to Settings, as they do on
  "Today", is carried over from that screen rather than stated.
  - _status_: `assumed`
- **An empty day and an empty month.** That the day list says so explicitly is carried
  over from "Today" (its R15), not stated here.
  - _status_: `assumed`
- **Reloading.** Whether a month is reloaded each time it is shown, and whether pull to
  refresh exists, was not asked. R18 forbids presenting stale entries as current, which
  bounds the answer but does not give it.
  - _status_: `assumed`
- **Entries without a start.** The schema allows `start` to be null. Such an entry has no
  day to stand on; that it is left out is the plain reading, not a decision.
  - _status_: `assumed`
- **Non-functional conventions.** Accessibility, surviving rotation and process death, and
  the layout on wide screens follow what the project already does on its other screens.
- **R1 fills the navigation bar.** Five destinations is the most Material 3 allows; a later
  top-level area would need a different navigation pattern. R1 also supersedes, once more,
  the "exactly three top-level destinations" recorded in `app-shell-scaffold.md`; that
  artefact was not amended.
- **Stabilisation gate.** R-13 is `mvp: false`; the mission spec forbids it going `active`
  before the MVP is stabilised. This artefact lets the item reach `detail: fine`; it does
  not lift that gate.
