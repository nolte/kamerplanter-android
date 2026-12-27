---
id: F-13
title: See what care is due across all plants
status: draft
roadmap_item: R-9
sprint: null
created: 2026-12-27
ended: null
verifies_sprint_value: null
consistency_check:
  - performed_at: 2026-12-27
    agent_version: feature-consistency-reviewer@d9210d1
    findings:
      - kind: overlap
        target: F-14 acceptance-3, -4, -6 ↔ F-13 acceptance-5, -6
        resolution: proceed
      - kind: drift
        target: project/requirements/app-shell-scaffold.md:57-59 (exactly three destinations)
        resolution: proceed
      - kind: drift
        target: project/roadmap.md R-9 (body named tasks, read coarse)
        resolution: proceed
      - kind: drift
        target: core/network/.../PlantList.kt:61-67 (urgency is an open string)
        resolution: proceed
      - kind: drift
        target: spec/api/openapi-client-integration/en.md:111-115 (R-COMPAT-3, R-COMPAT-4)
        resolution: revisit-after the dashboard route's answer on a light-mode and an older instance is established
      - kind: drift
        target: project/requirements/todays-care.md R4, R17 (claimed by range, asserted by nothing)
        resolution: proceed
      - kind: prior-art
        target: core/network/.../PlantMapping.kt:26-32, NetworkPlantsClient.kt:195-219, NetworkPlantPageClient.kt:115-133
        resolution: proceed
      - kind: prior-art
        target: feature/plants/.../PlantsScreen.kt:406-423 (care labels)
        resolution: proceed
      - kind: prior-art
        target: feature/plants/.../PlantListState.kt:13-68 (state vocabulary)
        resolution: proceed
      - kind: prior-art
        target: app/.../MainActivity.kt:225-231 (tab ViewModels survive navigation)
        resolution: proceed
---

## Description

A plant owner doing their round has to open each flagged plant to learn what it needs: the
plant list marks that something is open, the detail screen says what. This feature gives the
app one place that answers the question for the whole collection. A "Today" destination in
the bottom bar lists every open care reminder the instance reports — what is overdue, what is
due today, and what comes next — with the plant it belongs to, and a tap opens that plant.

The instance decides what is due and how urgent it is; the app renders its answer and
computes nothing from dates. Acting on a reminder from this list is F-14.

Decomposed from the confirmed requirement set in `project/requirements/todays-care.md`
(R1–R7, R14–R16). R17 — the plant list's care flag and the detail screen's confirm stay as
they are — carries no criterion here: it is a non-change, held by the tests those two
surfaces already have.

## Acceptance criteria

- [ ] **acceptance-1** The bottom bar carries a fourth destination, "Today", as its first entry, and the app still opens on the destination it opened on before.
- [ ] **acceptance-2** The Today view lists the open care reminders of all plants in three sections — overdue, due today, upcoming — taken from the urgency the instance reports and in the instance's order, and shows no tasks.
- [ ] **acceptance-3** Each entry shows the plant's name, its species where the instance supplies one, the kind of care, and the due date where there is one, and no photo.
- [ ] **acceptance-4** Tapping an entry outside its action controls opens that plant's detail screen.
- [ ] **acceptance-5** A reminder whose kind of care the app has no name for is listed under a neutral label, and one whose urgency the app does not know is listed in the last section; neither is dropped.
- [ ] **acceptance-6** The list reloads each time the view is shown, when the user pulls to refresh, and after a plant's care was changed elsewhere in the app.
- [ ] **acceptance-7** A list that cannot be loaded shows a message with a way to try again, and no earlier list is shown as if it were current.
- [ ] **acceptance-8** Nothing due, no connected instance, and a refused credential are three visibly different states: the first says nothing is due, the other two point to Settings and offer no retry.

## Test hooks

- **acceptance-1** — `app/src/androidTest/.../AppLaunchTest.kt` (`theAppLaunchesAndShowsItsFourTabs`): four tabs, "Today" first in the destination order the bar is built from, Capture selected at launch — passing
- **acceptance-2** — `NetworkCareOverviewClientTest` (all plants, order kept, no re-sort) and `TodayViewModelTest` (three sections by `urgency`, never by date); `TodayStatesTest` on the rendered section headers — passing
- **acceptance-3** — `TodayStatesTest`: an entry's rendered name, species, kind of care and due date, and an entry without species and date — passing
- **acceptance-4** — `TodayStatesTest` (`tappingAnEntryOpensItsPlant`) asserting the navigation callback with the entry's plant key; there are no action controls yet, so the second half of the hook waits for F-14 — passing
- **acceptance-5** — `NetworkCareOverviewClientTest` and `TodayViewModelTest` feeding an unknown `reminder_type` and an unknown `urgency`; `TodayStatesTest` on the neutral label — passing
- **acceptance-6** — `TodayViewModelTest` counting loads on each show, on refresh, and on a `PlantDataChanges` signal, including one that arrives while an answer is in flight — passing
- **acceptance-7** — `TodayViewModelTest`: a failed reload after a successful one yields the failure state, not the earlier content — passing
- **acceptance-8** — `TodayViewModelTest` on the outcomes; `TodayStatesTest` (`theStatesWithoutAListDoNotReadTheSame`) that they render differently and which of them offer a retry — passing

## Consistency notes

**2026-12-27, first pass (`feature-consistency-reviewer@d9210d1`).** No overlap or
duplication with F-1 through F-12 — established: the reviewer found no criterion on care,
reminders or a fourth destination in the corpus.

**Overlap with F-14 — `proceed`.** Established from the two drafts: both features assert the
content of the same list. F-13 owns what the list shows as reported by the instance; F-14
owns what the user has done to it and not yet sent. The two meet on every reload: an entry
with an action still held is withheld from a reloaded list until the action is sent or
undone, and an entry F-14 restores is restored into whatever list is then current. F-14 is
not independently acceptable — it has no surface without F-13 — and F-13's tap target
excludes F-14's controls (acceptance-4). Merging would put sixteen criteria in one feature
and hide which half failed.

**Drift against `app-shell-scaffold.md` — `proceed`.** Established:
`project/requirements/app-shell-scaffold.md:57-59` says "exactly three top-level
destinations", `MainActivity.kt:121` calls them final, and `AppLaunchTest` is named for
three. The later confirmed requirement (`todays-care.md` R1) is the newer decision and wins;
acceptance-1's hook names the test that would otherwise keep asserting three. The
fourth entry's position was settled by the operator on 2026-12-27: first in the bar.

**Drift against the roadmap body — `proceed`.** Established at review time: R-9's body named
tasks and read `coarse`. It was rewritten from the requirement artefact and promoted to
`fine` in the same change that adds this file, so the parent no longer contradicts
acceptance-2.

**Open urgency vocabulary — `proceed`.** Established: the schema types `urgency` as a plain
string (`core/network/openapi/openapi.json`, `CareDashboardEntryResponse`), and
`PlantList.kt:61-67` treats only `overdue` as special. acceptance-5 was widened so an unknown
urgency lands in the last section, following that precedent. The wire string for "due today"
is pinned nowhere in this repo — unestablished here; the requirement artefact cites the
backend source for the three values.

**Instances without the route — `revisit-after`.** Unestablished: whether a light-mode or
older instance answers the dashboard route. It would be settled by one read against each;
that was not done. Until then acceptance-7 would render a 404 as a retryable failure, which
R-COMPAT-3 advises against. See Open questions.

**R4 and R17 — `proceed`.** Established: the draft claimed both by range without asserting
them. acceptance-3 now carries R4's "no photo"; R17 is declared criterion-free in the
description, as F-9 does for its non-changes.

**Prior art, all `proceed`.** Established by the reviewer at the cited lines: the dashboard
is already read twice (`NetworkPlantsClient.kt:195-219`, `NetworkPlantPageClient.kt:115-133`)
through one mapper (`PlantMapping.kt:26-32`) that keeps neither plant name nor species and
re-sorts, so it cannot serve acceptance-2 and -3 unchanged; the care labels and their
neutral fallback exist module-private in `PlantsScreen.kt:406-423`; the plant list already
tells not-connected, empty, failed and refused-credential apart (`PlantListState.kt:13-68`),
which is where acceptance-8's third state comes from; and a tab's ViewModel survives tab
switches (`MainActivity.kt:225-231`), which is why acceptance-6 says "each time the view is
shown" rather than "when opened". The third clause of acceptance-6 — reloading after a
change elsewhere in the app — goes beyond R7; it follows what the plant list does with
`PlantDataChanges` and has not been put to the operator.

**Module — settled by the operator on 2026-12-27.** The view lives in `feature/plants/`, in a
sub-package of its own, because the care labels, the state vocabulary and the navigation to
the plant page are module-private there. No new Gradle module is added.

**Deviation, recorded 2026-12-27 — built outside a sprint.** The operator asked for this
feature to be implemented while it is `draft` and `sprint: null`. The feature spec has no path
for that: `ready → in_progress` needs a sprint, and R-9 cannot be given one while the mission's
stabilisation gate holds (see the deviation recorded in `project/roadmap.md`). `status` is
therefore left as it was rather than moved by hand; the test hooks above record what exists.

**Design decisions, recorded 2026-12-27.** Nothing is written, so there is no write strategy.
Nothing is cached: the view shows only what the instance answered to the current question, a
reload keeps the list on screen — marked as refreshing only when the user pulled for it — and a failed reload replaces it
with the failure (acceptance-7). No input is taken. No notification is posted — R-11 owns
that. The three readers of the dashboard now share one parser and one route declaration
(`PlantMapping.kt`), and the view has a client of its own (`CareOverviewClient`) because for
it the dashboard is the answer rather than enrichment. Urgency is read from the instance's
string — `overdue`, `due_today`, anything else — and never from the date.

## Risks

- "Today" is the first bar entry but not where the app opens; the start destination stays
  on Capture by the operator's decision. A user may expect the first entry to be the start.
- A second copy of the dashboard mapping is where the list, the plant page and Today start
  disagreeing; `PlantMapping.kt` warns of exactly that. Widening the shared mapper is the
  safer route than a third reader.
- The dashboard's `species_name` is not the label the plant list builds (common name first,
  cultivar appended), so the same plant may read differently in two tabs.
- How far ahead the instance's "upcoming" reaches was not inspected. A long horizon would
  make the third section dominate the list.

## Open questions

- What does the dashboard route answer on a light-mode or older instance, and should that
  be an "unavailable here" state of its own, as F-4 has for detection?
