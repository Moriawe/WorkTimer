# WorkTimer — Spec (rewrite, 2026)

A personal Android app for logging work time per assignment, so filling in time reports is just reading numbers off the screen.

Single user, single device, fresh start (no migration of the old database).

---

## 1. Core concepts

| Term | Meaning |
|---|---|
| **Assignment** | A customer you work for. Created by typing a name, picked from a list. Can be archived. |
| **Block** | One continuous stretch of work on one assignment: start, stop. |
| **Running block** | The block that has a start but no stop yet. At most one exists. |
| **Gap** | Time between blocks (lunch, etc.). Never logged, never counted. |

There is no Pause. **Stop** closes the running block; the next **Start** opens a new one. Lunch is just the gap in between.

---

## 2. Data model (Room)

```kotlin
@Entity
data class Assignment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isArchived: Boolean = false,
    val createdAt: LocalDateTime,
)

@Entity(
    foreignKeys = [ForeignKey(Assignment::class, ["id"], ["assignmentId"])],
    indices = [Index("assignmentId"), Index("start")]
)
data class WorkBlock(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assignmentId: Long,
    val start: LocalDateTime,
    val stop: LocalDateTime?,          // null = running
    val autoStopped: Boolean = false,  // true = cut at midnight, needs review
)
```

- Times are stored as local wall-clock time (`LocalDateTime`). It's one user in one time zone; DST edge cases are accepted.
- **Chosen assignment** = the one Start uses. Kept in a small preferences file (DataStore) so the widget can read it. Set by picking an assignment, and by starting or switching. If it is missing or archived, Start falls back to the assignment of the most recent block.
- Assignments are never deleted, only archived, so old reports keep their names.

---

## 3. Rules / invariants

1. **At most one running block** (`stop == null`).
2. **No overlaps.** For any two blocks, `[start, stop)` must not intersect. A running block counts as `stop = now`. Saving an edit that would overlap is rejected with a message.
3. **`start < stop`** for every finished block.
4. **A block never crosses midnight.** It belongs to the date of its `start`.
5. **Midnight auto-stop.** If a block is still running at midnight, it is closed at `23:59` of its start day and marked `autoStopped = true`.
   - Enforced two ways: (a) an exact alarm / WorkManager job at midnight, and (b) a lazy check whenever the app or widget reads state ("running block started before today → close it"). (b) alone guarantees correctness; (a) keeps the widget display honest.
   - Days with an auto-stopped block show a warning until the block is edited (editing clears the flag).
6. Archived assignments can't be started, but their history stays and is shown in reports.

---

## 4. Timer behaviour

| Action | Condition | Result |
|---|---|---|
| **Start** | nothing running, a chosen (or last used) assignment exists and isn't archived | New block for it, start = now |
| **Start** | no assignments yet, or the chosen/last one is archived | Opens the assignment picker; picking there starts the timer |
| **Stop** | block running | Running block gets stop = now |
| **Switch to X** (app only) | block running | Running block stops at `now`, new block for X starts at the same `now` |
| **Pick X** (app only) | nothing running | Only chooses X for the next Start. **Does not start the timer.** |

---

## 5. Screens

### 5.1 Today (home)
- Big **Start / Stop** button.
- Assignment chip; tap opens the picker. Running: picking **switches**. Stopped: picking only **chooses** for the next Start.
- While running: "Running since 08:12", plus a live elapsed counter. When stopped it just says "Stopped".
- Today's total (hh:mm) and a **per-assignment split** for today.
- List of today's blocks; tap to edit, swipe to delete, "+" to add one manually.

### 5.2 Report
- Toggle **Week / Month**, arrows for previous/next period.
- Weeks start **Monday** (ISO weeks). The week view shows all 7 days, even when the week spans two months.
- The month view counts only that calendar month's days.
- Per day: date, total, and per-assignment split.
- Period totals card at the top: **total per assignment** and the grand total (the numbers to copy into the time report).
- Days with auto-stopped blocks are flagged.
- No export; reading off the screen is enough.

### 5.3 Assignments
- List of active assignments; "Add" with a name text field.
- Rename, archive. An "Archived" section lets you un-archive.

### 5.4 Block editor (dialog / sheet)
- Assignment picker, date, start time, stop time.
- Validation: start < stop, same day, no overlap with other blocks.
- Used for both editing and adding blocks on any day (past days included).

---

## 6. Widget (Jetpack Glance)

- **Small** (about 2×1).
- Shows the current/last assignment name, plus "since 08:12" when running or today's total when stopped.
- One toggle button: **Start / Stop**, which runs without opening the app (Glance `ActionCallback`).
- Tapping the assignment name opens the app (to switch assignment).
- If Start has no valid assignment (see §4), it opens the app's picker.
- The widget updates whenever a block changes (repository triggers `GlanceAppWidget.updateAll`) and after the midnight auto-stop.
- No per-second ticking; it shows the start time instead of a live counter.

---

## 7. Formatting

- Durations shown as **hh:mm**, with **exact minutes** and no rounding.
- Sums are computed from exact durations, then formatted. (No summing of already-rounded per-block values.)

---

## 8. Tech stack

- Kotlin, Jetpack Compose (Material 3), Navigation Compose.
- Room (with **KSP**, not kapt).
- Hilt (KSP).
- Jetpack Glance for the widget.
- WorkManager / AlarmManager for the midnight job.
- compileSdk / targetSdk = latest stable; minSdk = 34 (personal device runs Android 17).
- Unit tests for domain rules: overlap detection, midnight cut, per-day/week/month aggregation, week-spanning-month.

### Architecture sketch
```
data/      Room entities, DAOs, DB, repository impl
domain/    models, repository interfaces, use cases (StartTimer, StopTimer,
           SwitchAssignment, SaveBlock w/ validation, AutoStopIfPastMidnight,
           GetDaySummary, GetPeriodReport)
ui/        today/, report/, assignments/, blockeditor/, theme/
widget/    Glance widget + action callbacks
```
The timer state lives in the database (the running block), not in a ViewModel, so the app and the widget always agree.

---

## 9. Build order

1. Clean project skeleton (one package, updated Gradle/version catalog, KSP).
2. Data layer + domain rules + unit tests.
3. Assignments screen.
4. Today screen (start/stop/switch, today's split).
5. Block editor (add/edit past blocks, overlap validation).
6. Report screen (week/month).
7. Midnight auto-stop + review flag.
8. Glance widget.

---

## 10. Out of scope

Pause button, export/CSV, multiple users, sync/backup, sub-tasks, project codes, rounding rules, overnight work.
