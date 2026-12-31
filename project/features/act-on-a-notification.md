---
id: F-17
title: Open, confirm or postpone from the notification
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

A notification leads somewhere: care opens the plant, anything else opens that one message.
Care can also be answered on the spot, with "Done" or "Remind me tomorrow", without opening
the app. If the answer does not reach the instance, the notification comes back and says so.

Decomposed from `project/requirements/android-notifications.md` (R19–R24, R29).

## Acceptance criteria

- [ ] **acceptance-1** Tapping a care notification opens that plant's page, and Back stays inside the app.
- [ ] **acceptance-2** Tapping any other notification shows that message in full, with a way to the plant where it concerns one, and lists no other messages.
- [ ] **acceptance-3** "Done" records the care on the instance without opening the app and removes the notification.
- [ ] **acceptance-4** "Remind me tomorrow" snoozes the care by one day; it is announced again after that day if it is still open.
- [ ] **acceptance-5** An answer that does not reach the instance, or that it refuses, brings the notification back with a note that it failed, and is not repeated without the user.
- [ ] **acceptance-6** A user whose role only permits reading is offered neither answer.
- [ ] **acceptance-7** Tapping a notification does not mark it as read on the instance.

## Test hooks

- **acceptance-1** — `NotificationTargetTest` for the route; device run for Back — pending
- **acceptance-2** — `NotificationTargetTest`; `MessageScreenTest` on the rendered message — pending
- **acceptance-3** — `NetworkInboxClientTest` for the request; `AnswerCareTest` for the notification; test instance — pending
- **acceptance-4** — `NetworkInboxClientTest`; `AnswerCareTest`; `NotificationPlannerTest` for the return — pending
- **acceptance-5** — `AnswerCareTest` with an unreachable, a refusing and an unauthorised client: one call each — pending
- **acceptance-6** — `NotificationPlannerTest` with a viewer — pending
- **acceptance-7** — `NetworkInboxClientTest`: no request to the read route exists in the client — pending

## Consistency notes

Not checked yet.

## Risks

- On `v0.6.1` a repeated "Done" is not recognised as a repetition. The app therefore never
  retries, also not when the answer was lost on the way back.
- A backend newer than `v0.6.1` refuses "Done" before the care's UTC day begins, one or two
  hours after midnight in Germany.
- F-14 confirms and snoozes from "Today" with an undo. Here there is none, by decision.
