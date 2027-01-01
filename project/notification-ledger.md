# Notification ledger

One entry per event the app may tell the user about, as `spec/android/notifications-alerting/`
(in `nolte/claude-android-engineering`) requires before an event is implemented. The decisions
come from [`requirements/android-notifications.md`](requirements/android-notifications.md).

## Common to every event with a channel

- **Continuity:** a point event.
- **Gate:** 6 (await). Gate 3 (presence) was rejected because the event outlives the session in
  which it is found; it still decides care while "Today" is open. Gate 5 (interrupt) would be
  the more expensive one: nothing here is lost within minutes, and R11 rules it out.
- **Importance:** default, not low. The user switched these messages on and expects to hear
  them; one check sounds at most once (R9).
- **Visibility:** `VISIBILITY_PRIVATE` with a public version that names the kind only (R12).
- **Delivery:** scheduled, by an hourly WorkManager check. A missed check is made up for by the
  next one. Text is composed on the device, except for unknown kinds, whose text is the
  instance's in the language it wrote it.
- **Grouping:** group `inbox` with one constant summary.
- **Dismissal:** auto-cancel on tap. A swiped notification does not return for its occasion.
- **Degradation:** with the permission withheld or notifications blocked, the settings say so
  beside the switch (R32). A single blocked channel is the user's choice and is not reported.
- **Permissions:** `POST_NOTIFICATIONS`, asked for when the switch is turned on. Also
  `ACCESS_LOCAL_NETWORK`, which the app already requests; its absence is reported when a check
  does not reach the instance (R35).

## Care is due

- **Origination:** app's own schedule (the instance's morning run, found by polling)
- **Time sensitivity:** soon
- **Actionability:** decision: confirm or postpone
- **Consequence of missing it:** mild to moderate: the plant suffers
- **Channel:** `care` / "Care" / `IMPORTANCE_DEFAULT`
- **Category:** `CATEGORY_REMINDER`
- **Public version:** "Care due"
- **Presence behaviour:** "Today" tab open: list refreshes, no notification. Elsewhere in the app and outside: notification
- **Update key:** `care:<plant>:<kind>`
- **Stale when:** answered, confirmed or read elsewhere, or disconnected
- **In-app path:** "Today" tab and the plant's page
- **Test hook:** F-16 acceptance-1, F-17 acceptance-4, F-19 acceptance-1 to -3, F-18 acceptance-3

## Watering is overdue and rose a level

- **Origination:** app's own schedule
- **Time sensitivity:** soon
- **Actionability:** decision: confirm or postpone
- **Consequence of missing it:** moderate: the plant may die within days, not minutes
- **Channel:** `care` / "Care" / `IMPORTANCE_DEFAULT`
- **Category:** `CATEGORY_REMINDER`
- **Public version:** "Care due"
- **Presence behaviour:** as for due care
- **Update key:** `care:<plant>:watering`, replacing the due message
- **Stale when:** as for due care
- **In-app path:** "Today" tab and the plant's page
- **Test hook:** F-16 acceptance-1, F-19 acceptance-4

## A task is due

- **Origination:** app's own schedule
- **Time sensitivity:** soon
- **Actionability:** acknowledgement in the app; the task is completed in the web interface
- **Consequence of missing it:** mild inconvenience
- **Channel:** `tasks` / "Tasks" / `IMPORTANCE_DEFAULT`
- **Category:** `CATEGORY_REMINDER`
- **Public version:** "Task"
- **Presence behaviour:** notification in all three cases
- **Update key:** `task.due:<task>`
- **Stale when:** completed, moved or read elsewhere, or disconnected
- **In-app path:** none beyond the message view (R20); see Deviations
- **Test hook:** F-16 acceptance-1, F-19 acceptance-1

## A task was assigned to the user

- **Origination:** third party
- **Time sensitivity:** soon
- **Actionability:** acknowledgement
- **Consequence of missing it:** mild inconvenience
- **Channel:** `tasks` / "Tasks" / `IMPORTANCE_DEFAULT`
- **Category:** `CATEGORY_STATUS`
- **Public version:** "Task"
- **Presence behaviour:** notification in all three cases
- **Update key:** `task.assigned:<task>`
- **Stale when:** read or completed elsewhere, or disconnected
- **In-app path:** none beyond the message view (R20); see Deviations
- **Test hook:** F-16 acceptance-1, F-19 acceptance-1

## Frost is expected

- **Origination:** app's own schedule
- **Time sensitivity:** soon, by the evening
- **Actionability:** decision: protect the plants
- **Consequence of missing it:** loss of plants, but over hours
- **Channel:** `frost` / "Frost" / `IMPORTANCE_DEFAULT`
- **Category:** `CATEGORY_RECOMMENDATION`
- **Public version:** "Frost warning"
- **Presence behaviour:** notification in all three cases
- **Update key:** `frost:<site>:<date>`
- **Stale when:** the night has passed, read elsewhere, or disconnected
- **In-app path:** none beyond the message view (R20); see Deviations
- **Test hook:** F-16 acceptance-1, F-19 acceptance-6

## The instance sends a kind the app does not know

- **Origination:** third party
- **Time sensitivity:** unknown, taken as soon
- **Actionability:** acknowledgement
- **Consequence of missing it:** unknown, taken as mild
- **Channel:** `general` / "Other messages" / `IMPORTANCE_DEFAULT`
- **Category:** `CATEGORY_STATUS`
- **Public version:** "Message"
- **Presence behaviour:** notification in all three cases
- **Update key:** `message:<entry>`
- **Stale when:** read elsewhere, or disconnected
- **In-app path:** none beyond the message view (R20); see Deviations
- **Test hook:** F-16 acceptance-2

## An answer from a notification failed

- **Origination:** the user's own action
- **Time sensitivity:** soon
- **Actionability:** decision: answer again
- **Consequence of missing it:** mild: the care stays open and the user believes it is done
- **Channel:** `care` / "Care" / `IMPORTANCE_DEFAULT`; the answered notification returns with a note
- **Category:** `CATEGORY_REMINDER`
- **Public version:** "Care due"
- **Presence behaviour:** notification in all three cases
- **Update key:** the tag of the notification that was answered
- **Stale when:** as for due care
- **In-app path:** "Today" tab and the plant's page
- **Test hook:** F-17 acceptance-5

## Events without a channel

- **The instance's daily summary** (`system.daily_summary`): gate 1 (silence). It repeats care
  already announced. In-app path: "Today". Test hook: F-16 acceptance-3.
- **The instance cannot be reached:** gate 1 (silence), a recoverable failure. In-app path: the
  time of the last successful check in the settings. Test hook: F-15 acceptance-3.
- **The instance refuses the credential:** gate 1 (silence) by decision (R26). In-app path: the
  reason beside the switch. Test hook: F-15 acceptance-4.
- **Android withholds the local network:** gate 1 (silence) as a notification. In-app path: the
  missing permission beside the switch (R35). Test hook: F-15 acceptance-6.
- **Android restricts the app's background data:** gate 1 (silence) as a notification. In-app path:
  the reason beside the switch (R36). Test hook: F-15 acceptance-8.

## Deviations

- **Tasks, frost and general messages have no lasting place in the app.** The spec asks that
  every notified event also be reachable without its notification. The operator declined a
  message list (Q8 in the requirements); until the calendar (R-13) shows tasks, a swiped
  message is found only in the web interface.
