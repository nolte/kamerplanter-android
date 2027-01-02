# Roadmap

The prioritised queue governed by `spec/project/roadmap/`: highest priority at the top.
Items are added and retargeted by the `roadmap-plan` skill, never by hand; the
detail-level invariant is enforced by `roadmap-refine`. Every item carries its own inline
YAML block and cites at least one outcome from [`goals.md`](goals.md).

Item IDs are `R-<n>`, assigned monotonically and **never reused** across the project's
lifetime, even after an item is deleted or cancelled.

The queue is deliberately flat: reading order alone expresses priority, so there is no
phase grouping that could drift out of step with it.

`project/mission.md` names the MVP as **R-1 plus R-2**, and those two carry `mvp: true`.
Every other item carries `mvp: false` deliberately, not by default — they are the work that
follows the MVP rather than the work that constitutes it. The flags are set only by
`roadmap-plan`; note that `true → false` is forbidden once an item has entered
`status: active`, so a flag on an active item is a one-way decision.

<!--
Recorded operator override, 2026-08-13, per spec/project/requirements-elicitation/
§Consumer contract. R-1 and R-2 each rest on a confirmed requirement artefact
(`project/requirements/backend-connection.md` and `project/requirements/pest-detection.md`,
both U_gate 0.85), and both are `detail: fine`. R-3 through R-7 are queued against their
GitHub issues — each of which already carries a verified backend endpoint surface — but
without an elicited artefact, which is what the override covers. It is bounded by a rule
rather than open-ended: no item is promoted to `detail: fine` before `requirements-elicit`
has run for it. `fine` means near-term, and near-term means understood, which is why R-3
through R-7 sit at `coarse` or `backlog`.
-->

<!--
Recorded state, 2026-12-27. R-3 through R-6 read `proposed` although their work has shipped,
and that is deliberate rather than stale. The mission spec's stabilisation gate forbids a
post-MVP item (`mvp: false`) from going `active` while `mvp_status` is anything short of
`stabilised`, so the status cannot follow the code until the MVP (R-1 plus R-2) is stabilised. What shipped:
R-3 — 16 KB-aligned UVC libraries, issue #14 via #19 (its description below still states the
problem as it was); R-4 — the plant list and its filters, issue #9 still open on its last
criterion; R-5 — the detail screen, issue #11 via #44; R-6 — diary create, edit, delete and
photos via #37 and #45, issue #12 still open until its write criteria are verified against a
test instance. None of the four has a feature file. R-8 is `active` under the same gate
without a recorded override; that predates this note and is left for the operator to settle.
-->

<!--
Recorded operator override, 2026-12-27, per spec/project/requirements-elicitation/
§Consumer contract. R-9 through R-12 are queued without an elicited requirement artefact.
They come from a comparison of the app against the backend's capability surface, which named
the gaps but did not elicit what each should do. The override is bounded the same way as the
one above: all four sit at `coarse`, and none is promoted to `detail: fine` before
`requirements-elicit` has run for it.
-->

<!--
Recorded operator deviation, 2026-12-27, from the mission spec's stabilisation gate, for R-9
only. The spec provides no exception to this gate, so this is a deliberate departure from
it, not an override it sanctions. The gate forbids a post-MVP item (`mvp: false`) from going `active`, and its features
from entering `in_progress`, while `mvp_status` is anything short of `stabilised`. The
operator decided in the planning session of that day that R-9 may be built ahead of
stabilisation; no further rationale was recorded, and R-4 through R-8 were built the same
way without one. The deviation does not change R-9's status by itself —
it stays `proposed` until work on one of its features begins — and it covers no other item. A second hurdle is not settled
here: a feature may only enter `in_progress` with a sprint assigned, and F-13 and F-14 have
none.
R-9 reached `fine` the same day through `requirements/todays-care.md`, as the override
above requires.
-->

<!--
Recorded operator deviation, 2026-12-31, from the same stabilisation gate, for R-11 only. The
operator approved the implementation plan of that day, which proposed building R-11 ahead of
stabilisation. As with R-9, the item stays `proposed` and its features stay `draft` without a
sprint; the test hooks in the feature files record what exists.
-->

<!--
Recorded operator deviation, 2027-01-01, from the same stabilisation gate, for R-13 only. The
operator approved building the calendar ahead of stabilisation, on the grounds that it only
reads and leaves the existing views as they are. As with R-9 and R-11, the item stays
`proposed` and its features stay `draft` without a sprint.
-->

<!--
Recorded operator deviation, 2027-01-02, from the same stabilisation gate, for R-12 only. The
operator started the implementation plan of that day, which proposed building the phase part of
R-12 ahead of stabilisation. As with R-9, R-11 and R-13, the item stays `proposed` and its
features stay `draft` without a sprint. R-12 also stays `coarse`: its phase part has
requirements, its other two parts do not.
-->

### R-1 — Connect the app to a self-hosted kamerplanter instance

```yaml
id: R-1
title: Connect the app to a self-hosted kamerplanter instance
detail: fine
outcomes: [O-1, O-5]
target_sprint: 1
mvp: true
status: active
```

A plant owner reaches their own instance in whichever way fits the moment — scanning the
pairing QR code shown in the web UI, pasting an API key, or pointing the app at a
credential-free light-mode instance. Nothing is stored before it has been verified against
the instance, the secret is held under an Android Keystore key rather than in clear text,
and the connection can be changed or removed from Settings at any time. This item also
delivers the generated OpenAPI client that every later network-bearing item consumes, which
is why it sits at the top of the queue.

- [ ] Generated API client from a pinned schema with recorded provenance
- [ ] Connection model and its state machine
- [ ] Keystore-backed credential storage
- [ ] QR pairing path
- [ ] API key path
- [ ] Light-mode path
- [ ] Verification before persist, plus tenant resolution
- [ ] Session lifecycle: refresh, rotation, 401 teardown
- [ ] Credential seam and request interceptor in `core/network/`
- [ ] Settings surface: connection state, change, disconnect
- [ ] Transport security policy and version-incompatibility diagnostics

### R-2 — Identify a pest from a microscope or phone photo

```yaml
id: R-2
title: Identify a pest from a microscope or phone photo
detail: fine
outcomes: [O-2]
target_sprint: 2
mvp: true
status: proposed
```

The user picks an image source — the phone camera for a damage pattern, the USB microscope
for the animal itself — and their instance returns its identification, rendered with marked
regions, confidence and the beneficial-insect warning. This closes the open upload half of
issue #1, whose own body defers to "the existing upload / identification flow" that this
item is. Recognition never happens on the device; the app captures, uploads and renders,
and the instance decides.

- [ ] Capture a pest image from phone camera or microscope
- [ ] Receive an identification for a captured image
- [ ] Read what the instance found
- [ ] Act on a finding and revisit past detections
- [ ] Offer pest detection only where the instance supports it

### R-3 — Ship builds that run without system warnings

```yaml
id: R-3
title: Ship builds that run without system warnings
detail: coarse
outcomes: [O-6]
target_sprint: null
mvp: false
status: proposed
```

The UVC native libraries are aligned for 4 KB memory pages, so Android 15+ shows a
page-size warning over the app and a Play release would be rejected. Independent of every
other item in the queue.

### R-4 — See your plants as a filterable list

```yaml
id: R-4
title: See your plants as a filterable list
detail: coarse
outcomes: [O-3]
target_sprint: null
mvp: false
status: proposed
```

Each plant appears with a photo, its name, species and location, and the ones with open
care actions are visibly flagged so the list answers "what needs me today" at a glance.

### R-5 — Open one plant for its full picture

```yaml
id: R-5
title: Open one plant for its full picture
detail: coarse
outcomes: [O-3]
target_sprint: null
mvp: false
status: proposed
```

Master data, growth phase, open care actions, photos and recent entries gathered in one
screen, which is also where a pest check gets bound to that particular plant. This item also
carries requirement R24 from `project/requirements/pest-detection.md` — the per-plant
detection history — which moved here on 2026-08-13 because it needs this surface and could
not be verified from R-2 without deadlocking it.

### R-6 — Record what you saw, with photographs

```yaml
id: R-6
title: Record what you saw, with photographs
detail: backlog
outcomes: [O-4]
target_sprint: null
mvp: false
status: proposed
```

Diary entries carrying photos from either camera, still readable and editable weeks later.

### R-7 — Open the app straight from an instance link

```yaml
id: R-7
title: Open the app straight from an instance link
detail: coarse
outcomes: [O-1]
target_sprint: null
mvp: false
status: proposed
```

Scanning an instance's `/connect` link opens the app with the server address already filled
in, instead of dead-ending in a browser.

### R-8 — Add a plant, by photo or by hand

```yaml
id: R-8
title: Add a plant, by photo or by hand
detail: fine
outcomes: [O-7]
target_sprint: null
mvp: false
status: active
```

A plant owner adds a plant without leaving the app: photograph it and let the instance
identify the species, or enter it by hand. Both routes end in the same pre-filled, editable
form, nothing is written until the user confirms it, and the photo taken along the way becomes
the plant's cover picture.

Requirements are elicited and confirmed in
[`requirements/plant-capture.md`](requirements/plant-capture.md) (`U_gate` 0.85), which is
what let it reach `fine` without further elicitation. Decomposed into
[`features/add-a-plant.md`](features/add-a-plant.md) (F-12) and `active` since 2026-09-02,
when the manual route shipped from issue #50 ahead of any sprint — the same way sprint 2's
subject did. Needs R-1's generated API client, and sits beside R-4 and R-5, which show
plants but cannot create one.

### R-9 — See today's care across all plants and tick it off

```yaml
id: R-9
title: See today's care across all plants and tick it off
detail: fine
outcomes: [O-3]
target_sprint: null
mvp: false
status: proposed
```

A plant owner doing their round sees, in one "Today" view, every care reminder their instance
reports as open — what is overdue, what is due today and what comes next — and confirms or
snoozes each one from the list instead of opening the plants one by one. The instance decides
what is due; the app renders it and sends the two actions, holding each for a few seconds so
a mis-tap can be undone. Tasks from task planning are not part of it.

Requirements are elicited and confirmed in
[`requirements/todays-care.md`](requirements/todays-care.md) (`U_gate` 0.8), which is what
let it reach `fine`. Decomposed into
[`features/see-due-care-across-plants.md`](features/see-due-care-across-plants.md) (F-13) and
[`features/confirm-or-snooze-from-list.md`](features/confirm-or-snooze-from-list.md) (F-14).

- [ ] See what care is due across all plants
- [ ] Confirm or snooze a reminder from the list, with undo

### R-10 — Log watering and feeding where it happens

```yaml
id: R-10
title: Log watering and feeding where it happens
detail: coarse
outcomes: [O-4]
target_sprint: null
mvp: false
status: proposed
```

Standing at the plant, the user records a watering or a feeding — amount, fertiliser, and
EC/pH where measured — so the instance's history reflects what was actually done. O-4 is the
closest existing outcome (recording at the plant); whether it needs its own is open.

### R-11 — Be notified on the phone when something needs attention

```yaml
id: R-11
title: Be notified on the phone when something needs attention
detail: fine
outcomes: [O-3]
target_sprint: null
mvp: false
status: proposed
```

The messages in the instance's notification inbox — due care, overdue watering, tasks, frost
warnings — appear as Android notifications without the app being open, and care can be
confirmed or put off until tomorrow from the notification itself. The app polls the instance
about once an hour; push delivery is out of scope. O-3 is the closest existing outcome,
though it speaks of plants while tasks and frost reach beyond them. Requirements are
confirmed in [`requirements/android-notifications.md`](requirements/android-notifications.md)
(`U_gate` 0.8), which is what let it reach `fine`. Decomposed into
[`features/switch-on-notifications.md`](features/switch-on-notifications.md) (F-15),
[`features/show-inbox-messages.md`](features/show-inbox-messages.md) (F-16),
[`features/act-on-a-notification.md`](features/act-on-a-notification.md) (F-17),
[`features/notifications-in-today.md`](features/notifications-in-today.md) (F-18) and
[`features/announce-once-on-time.md`](features/announce-once-on-time.md) (F-19).

- [ ] Switch notifications on and see that they work
- [ ] See what the instance has to say as notifications
- [ ] Be told once, and on the right day
- [ ] Open, confirm or postpone from the notification
- [ ] Learn of notifications in "Today", and not be told there twice

### R-12 — Change a plant's phase and its details from the phone

```yaml
id: R-12
title: Change a plant's phase and its details from the phone
detail: coarse
outcomes: [O-3]
target_sprint: null
mvp: false
status: proposed
```

The detail screen stops being read-only for master data: the user moves a plant to its next
growth phase, corrects its details, or removes it. Sits on the surface R-5 delivers.

The phase part is described in [`requirements/phase-change.md`](requirements/phase-change.md)
and decomposed into [`features/change-a-plants-phase.md`](features/change-a-plants-phase.md)
(F-24) and [`features/correct-the-phase-history.md`](features/correct-the-phase-history.md)
(F-25). Details and removal have no requirements yet.

### R-13 — See what is coming up in a calendar

```yaml
id: R-13
title: See what is coming up in a calendar
detail: fine
outcomes: [O-3]
target_sprint: null
mvp: false
status: proposed
```

A "Calendar" tab shows what the instance's calendar holds — tasks, phase transitions, tank
maintenance, waterings done and forecast — as a month grid with the selected day's entries
beneath it, filterable by category and read-only. O-3 is the closest existing outcome
(seeing what needs attention), though it speaks of today's state rather than of planning
ahead; requirements are confirmed in
[`requirements/calendar-view.md`](requirements/calendar-view.md) (`U_gate` 0.8) and
decomposed into F-20 to F-23.
