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
Nothing was tried against a running instance.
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
| `domain_objects` | yes | 0.85 | interpretation | vendored schema (`CalendarEventSchema`); backend enum read; teach-back items 3, 8, 9, 10 |
| `actors` | yes | 0.85 | interpretation | bounded context reflected in the teach-back, not contested |
| `acceptance_criteria` | yes | 0.8 | interpretation | each requirement below is observable; no criterion was phrased by the user |
| `edge_cases` | yes | 0.8 | specification | Q6 (past entries); teach-back items 7–10, put as assumptions and confirmed as a group |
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
- **R4** — WHEN the Calendar view is opened, it SHALL show the current month with today
  selected.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "C"; teach-back item 6
- **R5** — The user SHALL be able to move month by month in both directions without a
  limit, and SHALL be able to return to today with one control.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "C"
- **R6** — The app SHALL load the entries of the shown month from
  `GET /api/v1/t/{tenant_slug}/calendar/events` with a `start`/`end` window that covers at
  least that month.
  - _dimension_: `constraints` · _status_: `confirmed` · _source_: teach-back item 1
- **R7** — Entries that lie in the past SHALL be shown, visually subdued against today's
  and coming ones.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q6 = "C"

### An entry

- **R8** — An entry SHALL be placed on the day it falls on in the phone's time zone.
  Within a day, all-day entries SHALL come first and timed entries follow in order of time.
  - _dimension_: `domain_objects` · _status_: `confirmed` · _source_: teach-back item 8
- **R9** — An entry that spans several days SHALL appear on each day of its span.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 9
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

### Filtering

- **R15** — The Calendar view SHALL offer one filter chip per category; all categories
  SHALL be visible until the user hides one.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "B"
- **R16** — WHEN the user hides a category, its entries SHALL disappear from the day list
  and stop counting towards the day marks of R3.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q4 = "B"; teach-back item 4
- **R17** — The app SHALL keep the filter selection across restarts of the app until the
  user changes it.
  - _dimension_: `functional` · _status_: `confirmed` · _source_: Q7 = "A"

### When it does not work

- **R18** — WHEN a month cannot be loaded, the view SHALL show a message with a way to try
  again and SHALL NOT show entries loaded earlier as if they were current. The app SHALL
  NOT keep an offline copy.
  - _dimension_: `edge_cases` · _status_: `confirmed` · _source_: teach-back item 7

## Surviving assumptions / open risks

- **What the calendar draws on.** That it holds tasks, phase transitions, maintenance,
  waterings done and a watering forecast is read from the backend's five event sources
  (`task`, `phase_transition`, `maintenance_log`, `watering`, `watering_forecast`), not
  observed on a running instance. The bounded context and roadmap item R-13 name them on
  that footing.
- **The edge of a month.** `start` and `end` are calendar dates and the instance's window
  is not in the phone's time zone, while R8 places an entry by the phone's time zone. An
  entry late on the last day, or one that began before the month and runs into it (R9),
  can therefore belong to a day the plain month window does not return. R6 says "at least
  that month" for this reason; how much wider the window has to be, and whether the
  instance returns entries that merely overlap the window, was not established.
  - _status_: `assumed`
- **Which categories actually arrive.** The eleven values (`training`, `pruning`,
  `transplanting`, `feeding`, `ipm`, `harvest`, `maintenance`, `phase_transition`,
  `tank_maintenance`, `watering_forecast`, `custom`) come from the backend enum, not from
  the schema, where `category` is a free string. Which of them a real instance fills, and
  under which category a watering that already happened is filed, was not observed. R14 is
  what keeps a surprise visible.
- **Care reminders on the calendar.** Whether the care reminders of the "Today" tab appear
  here depends on whether the instance has turned them into tasks; that was not checked.
  The calendar may therefore show less, or other things, than "Today" for the same day.
  - _status_: `assumed`
- **How full a day gets.** The watering forecast can put one entry per plant on many days.
  Whether a day list then needs grouping or a cap was not asked; the filter of R15 is the
  only remedy decided here.
- **Which filter chips to offer.** R15 says one per category. Whether that means all known
  categories or only those present in the shown month was not asked.
  - _status_: `assumed`
- **A hidden category that the app does not know.** R14 shows unknown categories; whether
  such a category gets a chip of its own was not asked.
  - _status_: `assumed`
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
