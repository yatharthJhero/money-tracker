# Decision log

## D-001 — Android-native Kotlin direction
**Status:** Proposed  
**Reason:** User prefers Kotlin and the first target is Android.  
**Revisit if:** Research or technical constraints show a compelling reason.

## D-002 — Local-first MVP
**Status:** Proposed  
**Reason:** Reduce cost, complexity and exposure of sensitive financial data.  
**Revisit if:** A validated multi-device or backup requirement emerges.

## D-003 — Manual entry before automatic ingestion
**Status:** Proposed  
**Reason:** Establish a working product and validate the core transaction experience before adding unreliable integrations.  
**Revisit if:** User research demonstrates manual entry makes the product unusable and a safe ingestion path is feasible.

## D-004 — Build and validate in parallel
**Status:** Accepted  
**Reason:** User has 15–25 hours/week and placement preparation; a long discovery-only period is not practical.  
**Guardrail:** Keep early scope small and conduct lightweight interviews / feedback sessions alongside implementation.

## D-005 — Zero-investment constraint (₹0 budget)
**Status:** Accepted (mandatory project constraint, 2026-11-28)  
**Decision:** The project is developed and operated with a budget of ₹0.
- Use only free and open-source development dependencies.
- No paid APIs, cloud databases, hosting services or subscriptions.
- No services that require credit-card registration.
- No reliance on temporary free trials.
- All financial data stays on the user's device by default.
- Any potential monetary cost must be communicated to the developer **before** it is implemented.

**Reason:** Solo student project with no budget; on-device storage also reduces privacy exposure (see D-002).  
**How to apply:** Every new dependency or tool is checked for licence and cost before it is added, and its cost is recorded in `docs/TECH_STACK.md`.  
**Revisit if:** The developer explicitly approves a specific, costed exception.

## D-006 — Room 2.8.5 with KSP 2.3.6 for local persistence
**Status:** Accepted (verified by build and tests on 2026-11-28)  
**Decision:**
- Use `androidx.room` **2.8.5** (`room-runtime`, `room-compiler` via KSP, and the `androidx.room` Gradle plugin for schema export).
- Use KSP **2.3.6**.
- Keep the Kotlin Gradle plugin at the AGP 9.5.3 default, **2.2.10**.

**Reasons:**
- Room 2.8.5 is the latest stable 2.x release (2026-09-09). Its requirements are all met: Kotlin 2.0+ (since 2.7.0), minSdk 23+, and AGP 8.4+ for the Room Gradle plugin. The standard Android Room guide applies to it directly.
- Room 3.0 (`androidx.room3`, latest stable 3.0.3) was **not** chosen. It is a new major version focused on Kotlin Multiplatform: new packages, a mandatory `SQLiteDriver`, no SupportSQLite APIs, and coroutine-only APIs. Its 3.1 alphas require kotlinc 2.2. That is more change than this project needs now.
- KSP 2.3.1 was the first release to support AGP 9 built-in Kotlin. The Kotlin-prefixed line (`2.2.10-2.0.2`) predates that support.
- The Android Developers KSP migration page states that AGP 9.0–9.5 (default KGP 2.2.10) works with "KSP 2.3.0 and higher". Gradle's dependency report shows AGP's own KSP constraint (`2.2.10-2.0.2 -> 2.3.6`) being satisfied.
- KSP 2.3.7 raised KSP's Kotlin baseline to 2.3.20, and KSP's current compatibility table (written for 2.3.12) lists KGP 2.3.20–2.4.x. KSP 2.3.6 is therefore the newest release that stays close to this project's Kotlin version without requiring a Kotlin upgrade. It already includes the AGP 9 built-in-Kotlin fixes from 2.3.1, 2.3.2, 2.3.5 and 2.3.6.
- `room-ktx` is not added. In 2.8.5 it is an almost empty artifact (~6 KB): coroutine and `Flow` support live in `room-runtime`, which exposes `kotlinx-coroutines` as an API dependency.

**Caveat:** KSP does not publish an explicit statement that 2.3.6 supports KGP 2.2.10. Compatibility here rests on two things: the Android documentation above, and verification in this project. Both `assembleDebug` and the JVM and instrumented test suites pass (see `docs/PROGRESS_LOG.md`, 2026-11-28).  
**Revisit if:**
- AGP is upgraded to 9.6+. Per the Android docs, its default KGP becomes 2.4.20 and AGP stops constraining KSP, so choose a KSP version whose table covers that KGP.
- Kotlin is upgraded to 2.3.20+. Move to the latest KSP 2.3.x, but avoid 2.3.13, which shipped with a known defect.
- Room 3 becomes the documented default.

## D-007 — Keep the expense database out of cloud backup
**Status:** Accepted (implemented 2026-11-28; approved by the developer 2026-11-28)  
**Decision:** `money_tracker.db` (and its `-wal`, `-shm` and `-journal` files) is excluded from Android Auto Backup to the cloud.
- Android 12+ uses `res/xml/data_extraction_rules.xml`.
- Android 6–11 uses `res/xml/backup_rules.xml`.
- Direct device-to-device transfer on Android 12+ stays at the platform default (allowed).

**Reason:** With `android:allowBackup="true"` and the template rules, the database would be uploaded to the user's Google Drive backup. That contradicts D-005 and CLAUDE.md ("Do not transmit raw financial data off-device by default").  
**Trade-off:** If the user loses or resets the phone, expenses cannot be restored from cloud backup. The planned CSV export is the intended user-controlled backup path.  
**Alternatives considered:**
- Allow cloud backup (rejected by default: off-device).
- `android:allowBackup="false"` (rejected: also blocks device-to-device transfer on older Android versions).

**Verification:** Lint reports no errors for these files. The actual backup behaviour has not been exercised on a device.  
**Revisit if:** Users ask for cloud backup and explicitly opt in.

## D-008 — Manual entries store a calendar date as 12:00 local time
**Status:** Superseded by D-015 (2026-11-28). Kept as the record of how schema-version-1 rows were written; their `transaction_date` values are preserved unchanged.
**Decision:**
- The add-expense form asks for a date, not a time; it defaults to today and allows today or earlier.
- The date is stored in the existing `transaction_date` column (epoch milliseconds) as **12:00 noon in the device's time zone** on that date.
- `created_at` stores the real moment of saving.
- Dates are handled with a small `CalendarDate` class built on `java.util.GregorianCalendar`, not `java.time`.

**Reasons:**
- Noon is never skipped or repeated by daylight-saving changes.
- Noon keeps the same calendar date when viewed from any time zone within ±11 hours. Midnight would show as the previous day as soon as the phone moved one hour west.
- `java.time` needs API 26 (minSdk is 24) or core-library desugaring, which would be an extra dependency and build configuration. Material 3's DatePicker works on API 24 without it.
- No schema change was needed.

**Trade-offs:**
- Manual entries on the same day are ordered by insertion (`id`), not by a real time of day.
- Future imported transactions with real times will sort around noon for that day.

**Revisit if:** users need a time of day, or the project adopts desugaring / raises minSdk to 26.

**Known limitation (investigated 2026-11-28):** noon protects against daylight saving within one zone. However, the stored value is still an instant that is read in the device's *current* zone. After the phone moves 12 or more hours away (e.g. India → US West Coast, 13.5 h), every expense shows one day off. Findings: `docs/TRANSACTION_DATES.md`. Fixed by D-015.

## D-009 — Amount input: strict format, exact conversion, ₹99,99,99,999.99 maximum
**Status:** Accepted (implemented 2026-11-28)  
**Decision:**
- Amount text must be ASCII digits with an optional `.` and at most two decimals. `5.` and `.5` are allowed; surrounding whitespace is ignored.
- It is converted to paise with `BigDecimal`.
- Commas, signs, currency symbols, exponents and non-ASCII digits are rejected, each with a clear message.
- The maximum single expense is **₹99,99,99,999.99** (`99_999_999_999` paise).

**Reasons:**
- Float and Double cannot represent most decimal amounts exactly. For example, `0.29 * 100` is `28.999999999999996` as a Double.
- Accepting `1,000` or `10,5` risks silently misreading the amount, because a comma is a thousands separator in India but a decimal separator elsewhere.
- The cap is far below `Long.MAX_VALUE`, so summing tens of millions of maximum-size expenses for totals cannot overflow a `Long`. SQLite's `SUM` raises an error on integer overflow.

**Reconfirmed 2026-11-28:** the developer decided to keep this maximum after the technical review (`TECHNICAL_REVIEW.md` §1).

**Revisit if:** users need larger amounts or grouping commas in input.

## D-010 — One screen, ViewModel with StateFlow, manual wiring
**Status:** Accepted (implemented 2026-11-28)  
**Decision:**
- The add form and the transaction list share one Compose screen.
- `ExpenseViewModel` exposes `formState` and `listState` as `StateFlow`s and uses `viewModelScope`.
- Composables are stateless (state in, events out).
- `MainActivity` wires database → repository → ViewModel by hand.
- No Navigation library, no Hilt/Koin/Dagger, no `lifecycle-viewmodel-compose`.

**Reasons:**
- This is the smallest structure that meets the milestone, and it is easy for a solo intermediate developer to follow.
- Every library used was already on the classpath through Compose and Activity. The only new explicit dependencies are `lifecycle-viewmodel-ktx` and `lifecycle-runtime-compose`, which already resolved to 2.9.4 transitively, plus test-only `kotlinx-coroutines-test` (see `TECH_STACK.md`).

**Revisit if:** a second screen (e.g. edit expense or totals) makes navigation worthwhile, or manual wiring becomes repetitive.

## D-011 — Upgrade AndroidX Test to Espresso 3.7.0 / ext.junit 1.3.0 (test-only)
**Status:** Accepted (implemented 2026-11-28)  
**Decision:** The test dependencies `espresso-core` move from 3.5.1 to **3.7.0**, and `androidx.test.ext:junit` from 1.1.5 to **1.3.0**. These are the same coordinated androidx.test release (core 1.7.0, runner 1.7.0, monitor 1.8.0).  
**Reason:**
- Every Compose UI test failed on the API 37 emulator with `NoSuchMethodException: android.hardware.input.InputManager.getInstance`. Espresso 3.5.1 reaches that Android internal by reflection.
- The official AndroidX Test release notes list the fix in Espresso 3.7.0 (stable, 30 July 2025): "Use getSystemService instead of reflective InputManager.getInstance".
- 3.7.0 requires minSdk 21 and Kotlin 1.9+, both satisfied.

**Impact:**
- Test APK only. App runtime dependencies are unchanged.
- Gradle still resolves coroutines 1.9.0 for the tests, matching the app.

**Cost:** ₹0 (Apache 2.0).

## D-012 — Edit as a full-screen state and delete via a confirmation dialog, without a Navigation library
**Status:** Accepted (implemented 2026-11-28 on `feature/expense-management`; approved by the developer 2026-11-28)
**Decision:**
- **Edit** is a separate full-screen form (`EditExpenseScreen`) shown whenever `ExpenseViewModel.editState` is non-null. System Back is mapped to Cancel with `BackHandler`, which comes from `activity-compose` and is already a dependency. The original `ExpenseRoute` host was replaced by `MoneyTrackerApp` in D-021; edit-state ownership did not change.
- **Delete** asks for confirmation in a Material 3 `AlertDialog`. The dialog shows the amount, category, date and description.
- The add form, the edit form and the pending delete are separate pieces of state in the same `ExpenseViewModel`. Opening, saving or cancelling an edit therefore never changes an unfinished new expense.
- Feedback from all three flows goes through one `message` flow and one snackbar (`ExpenseMessage`). This replaces the earlier `ExpenseFormState.message`.
- Saving an edit keeps `id` and `createdAt` and calls `updateExpense`, never `addExpense`. If the date is unchanged, the original `transactionDate` instant is kept. A changed date is stored at 12:00 local time (D-008). *(Updated by D-015: the date is now an epoch day; an unchanged date keeps the stored timestamp, a changed one sets it to 12:00 UTC.)*
- The row actions are text buttons labelled "Edit" and "Delete". Screen-reader labels name the expense ("Edit expense: ₹125.50, Food, 28 Nov 2026").

**Reasons:**
- D-010 said to revisit navigation "if a second screen (e.g. edit expense) makes navigation worthwhile". With only one extra screen that needs no deep links or back stack, one `if` in the route is simpler than adding `navigation-compose`. It also needs no new dependency and no route or argument plumbing.
- Keeping the original instant when the date is unchanged protects future imported transactions, which have a real time of day, from being moved to noon by an unrelated edit.
- Text buttons avoid depending on `material-icons`, and plain words are clearer than icons for first-time users.

**Trade-offs:**
- The ViewModel now holds add, edit and delete logic (about 300 lines). If it grows much further, split edit into its own ViewModel.
- Edit state survives rotation but not process death (no `SavedStateHandle` yet). The same is true of the add form.
- There is no undo after a delete; the confirmation dialog is the safeguard.

**Revisit if:** a third screen appears (e.g. category totals or settings), deep links are needed, or users ask for undo.

## D-013 — Display whole-rupee amounts without decimals
**Status:** Accepted (requested by the developer 2026-11-28; implemented on `feature/expense-management`)
**Decision:** `MoneyFormatter.format` hides the decimal part only when the amount is an exact whole rupee. Otherwise it always shows both paise digits.
- `10000` → `₹100`; `10000000` → `₹1,00,000`.
- `4950` → `₹49.50`; `1` → `₹0.01`; `10` → `₹0.10`.

The rule applies everywhere amounts are shown: transaction rows, the delete dialog and screen-reader labels. All of them call `MoneyFormatter.format`.

Unchanged:
- Input still accepts up to 2 decimal places (D-009).
- Amounts are still stored as `Long` paise.
- The edit field gets plain digits from `MoneyFormatter.formatForInput` (`100`, `49.50`, `100000`): no symbol and no grouping, which the parser would reject.

**Why it is safe:** only integer arithmetic is used; nothing is rounded or truncated. Tests check, for every amount from 1 to 20,000 paise plus the boundaries up to ₹99,99,99,999.99, that:
- the displayed text, without `₹` and commas, parses back to exactly the same paise;
- the edit text round-trips the same way.

**Note:** other currency codes follow the same rule (`EUR 1,000,000`). The app does not create non-INR expenses yet.

## D-014 — Instrumented tests run against a separate application ID
**Status:** Accepted (the developer asked on 2026-11-28 for a separate test application ID or another safe method; implemented on `feature/expense-management`)
**Problem:** Gradle's `connected…AndroidTest` installs the app under test and **uninstalls it afterwards**. With the debug build as the test target, that deleted the real `com.yatha.moneytracker` app and every expense stored in it on the emulator. This happened on 2026-11-28.
**Decision:**
- A build type `isolated` (`initWith(debug)`, `applicationIdSuffix = ".isolated"`) is the instrumented-test target (`testBuildType = "isolated"`).
- Tests install and uninstall only `com.yatha.moneytracker.isolated` and `com.yatha.moneytracker.isolated.test`.
- Its launcher name is "Money Tracker (test)" (`app/src/isolated/res/values/strings.xml`).
- Command: `gradlew.bat connectedIsolatedAndroidTest`. The old `connectedDebugAndroidTest` task no longer exists.
- `ExampleInstrumentedTest` now asserts the package is `com.yatha.moneytracker.isolated`. If the test target is ever switched back to the real app, the suite fails instead of silently endangering data.
- `ui-test-manifest` is also added to `isolatedImplementation`. It is the same artifact as `debugImplementation`; nothing new is downloaded.
- `android.onlyEnableUnitTestForTheTestedBuildType=false` in `gradle.properties` keeps the JVM unit tests on the debug variant. Without it, AGP 9 would create unit tests only for `isolated`, which would break `testDebugUnitTest` and Android Studio's default variant.

**Also:** all instrumented tests use in-memory Room databases and never open `money_tracker.db`.
**Cost:** ₹0. No new dependency.
**Revisit if:** AGP removes `android.onlyEnableUnitTestForTheTestedBuildType`, or a dedicated test emulator is preferred.

## D-015 — Store the transaction date as an epoch day (calendar date)
**Status:** Accepted by the developer (2026-11-28): the epoch-day architecture, keeping the legacy `transaction_date` column, the edit date rule and the removal of `room-testing`. Implemented and verified on `feature/expense-management`; finalized for commit on 2026-12-18. Policy for legacy dates that cannot be recovered: D-016.
**Problem:** D-008 stored an instant (local noon), and every read depended on the device's current zone. Moves of 12 h or more showed the wrong date, and sorting by instant could disagree with calendar order. Evidence: `docs/TRANSACTION_DATES.md` and `TransactionDateTimeZoneTest`.

**Decision (as implemented):**
- **Schema version 2** adds `transaction_epoch_day INTEGER NOT NULL DEFAULT 0` (days since 1970-01-01) and the index `index_expenses_transaction_epoch_day_id` on (`transaction_epoch_day`, `id`). The epoch day is the source of truth for the date.
- `transaction_date` is kept, and every existing value is preserved. New manual entries write 12:00 UTC on the chosen date there. Future imports can store a real time.
- Display, editing, sorting and validation use the calendar date. "Today" stays the device's local date.
- `CalendarDate` does all conversions with integer arithmetic. It is checked against `java.time` for every date in years 1–9999 in JVM tests, and works on minSdk 24 without desugaring.
- Date-picker values (UTC milliseconds) are read only as UTC dates.
- **Edit rule (new):** when editing, the latest allowed date is the later of today and the expense's own date. Without it, an expense dated today in India could not be edited after flying west, because there it would be "in the future".
- **Migration** `MIGRATION_1_2`:
  - One transaction: `ALTER TABLE … ADD COLUMN`, then `UPDATE … SET transaction_epoch_day = floorDiv(transaction_date, 86 400 000)`, then `CREATE INDEX`.
  - No destructive fallback. No column is dropped or rewritten.
  - Registered in `MoneyTrackerDatabase.create`, the one function the app uses to open its database.

**Migration assumption:** every version-1 value is 12:00 on the chosen date in the phone's zone at the time of saving, at an offset between −12:00 and +14:00. Tzdata 2025.3 confirms every zone's offset at local noon since 1900 lies in that range.

**Correction (2026-11-28):** an earlier version of this entry said rows that could be ambiguous are "detectable beforehand". That overstated it:
- What can be identified is a window of stored values, UTC time of day 22:00–23:59 or exactly 00:00. It contains every row the conversion might get wrong.
- The same window also contains rows the conversion gets right (Hawaii, American Samoa, Fiji).
- Different dates entered in different zones produce *identical* stored values (28 Nov in Auckland = 27 Nov in Pago Pago). So legacy expenses entered above UTC+12 **cannot be individually detected**, and their original date **cannot be determined** from the database.

**What the conversion gets right and wrong:**
- **Exact** for every entry made above −12:00 and up to +12:00, which includes every entry made in India.
- **One day early** for entries made above +12:00: New Zealand summer time, Chatham, Tonga, Samoa, Tokelau, Kiribati Line/Phoenix Islands.
- **One day late** for entries made at exactly −12:00 (uninhabited; historically Kwajalein until 1993, Kanton until 1979).

**Testing note: `room-testing` not used** (removal accepted by the developer 2026-11-28). It was approved and tried, but its `MigrationTestHelper` crashes in this project with `AbstractMethodError`:
- Its schema reader needs `kotlinx-serialization` 1.8, while the app ships 1.7.3 (through Lifecycle 2.9.4).
- Instrumented tests run in the app's process, so the test APK must use the app's version.
- Using it would need an app dependency upgrade, which is out of scope ("no unrelated dependency upgrades").

The dependency was therefore removed again. Instead, `MigrationTest` builds a version-1 file from the committed `1.json` and opens it through `MoneyTrackerDatabase.create`. Room validates the migrated schema against the entities on open, and the test also compares it with a fresh install.

**Revisit if:** `room-testing` becomes usable, i.e. the app's `kotlinx-serialization` reaches 1.8+ through a normal upgrade. Also revisit if real-time imports arrive (they may need the `transaction_date` instant).

## D-016 — Policy for legacy dates the migration cannot recover
**Status:** Accepted by the developer (2026-11-28): **option A** is the default policy for this early-stage app, with its limitations documented here and in `docs/TRANSACTION_DATES.md` §6 and §9. So far it has been applied only to synthetic data in the isolated test app. Upgrading any existing regular installation still needs separate approval.
**Question:** what should `MIGRATION_1_2` do with version-1 rows whose stored value is in the uncertain window (UTC 22:00–23:59, or exactly 00:00)? Each such row has two candidate dates on consecutive days, and nothing in the row says which is right. `created_at` cannot settle it, because version 1 let edits move a date without changing `created_at`.

**Options:**

| Option | Window rows get | Right when | Wrong when |
|---|---|---|---|
| **A (implemented)**: UTC date of the stored value, for every row | The earlier candidate | Entered at −10:00 to −11:59 (Hawaii, French Polynesia, Cook Islands, American Samoa, Niue) | Entered above +12:00 (NZ summer, Chatham, Tonga, Samoa, Kiribati): one day early |
| B: keep the date the phone shows just before upgrading | The date in the device's zone at upgrade time | The phone is now less than 12 h from where the row was entered; no window row changes visibly | The phone has since moved 12 h or more (e.g. entered in Hawaii, upgraded in India) |
| C: A or B, plus mark window rows for the user to confirm | As A or B | — | Needs new UI; more work |

**Decision:** option A.
- The app is unreleased, so version-1 data exists only on the developer's own devices.
- Entries made in India are never in the window.
- **Limitations accepted:**
  - Window rows entered above UTC+12 get a date one day early; rows entered at exactly UTC−12 get one a day late.
  - Such rows cannot be told apart from correctly converted ones, so nobody can claim that every legacy date was recovered.
- Before upgrading a device whose data matters, run the read-only count in `docs/TRANSACTION_DATES.md` §7. That section explains what the count can and cannot establish.
- Because `transaction_date` is never changed by the migration, window rows can still be listed and corrected by hand after upgrading.

## D-017 — Align Core KTX, Activity Compose and Lifecycle with the versions already shipped
**Status:** Approved by the developer and implemented (2026-11-28). Verified and finalized for commit on 2026-12-18.
**Decision:**
- In `gradle/libs.versions.toml`:
  - `coreKtx` 1.10.1 → **1.16.0**
  - `activityCompose` 1.8.0 → **1.8.2**
  - `lifecycleRuntimeKtx` 2.6.1 → **2.9.4**
- These are the versions Gradle already resolved for the app at runtime, raised by the Compose BOM's libraries (`TECHNICAL_REVIEW.md` §2).
- `lifecycle-viewmodel-savedstate` is now declared explicitly, at the same Lifecycle version, because the app uses `SavedStateHandle` directly (D-018). It was already shipped through `androidx.activity:activity` and Lifecycle's atomic group.

**Verification:** every one of the 174 `:app` configurations was resolved before and after the change, and the results compared.
- **0 of 7 runtime classpaths changed.** The app, test and unit-test APKs get exactly the same library versions as before.
- All 7 compile classpaths rose to the runtime versions. `core-viewtree` 1.0.0 and `lifecycle-viewmodel-savedstate-android` 2.9.4 became visible at compile time; both were already shipped at those versions.

**Not done:** lint's suggestions (Core KTX 1.19.1, Activity 1.13.0, Lifecycle 2.11.1, Compose BOM 2026.11.01). Those would be upgrades, not an alignment, and need their own decision.

**Reasons:**
- The catalog no longer misstates what the app uses.
- The new code relies on Lifecycle 2.7+ APIs (`LifecycleEventEffect`, D-019) and `createSavedStateHandle` (D-018). Without the alignment it would compile only because the Compose BOM happens to raise Lifecycle.

**Revisit when:** the Compose BOM is upgraded. Keep these versions at or above what the BOM brings in.

## D-018 — Keep unsaved form input across process death with SavedStateHandle
**Status:** Approved by the developer and implemented (2026-11-28). Verified and finalized for commit on 2026-12-18.
**Decision:**
- `ExpenseViewModel` receives a `SavedStateHandle`. The factory passes `createSavedStateHandle()`, the activity's saved instance state.
- After every change, `ExpenseSavedState` copies the form state into the handle, and `init` restores it.
- **Only `String`, `Long`, `Boolean` and `null` values are stored**: never an `Expense`, a database object or the repository. Text longer than 1,000 characters is stored cut to that length. Valid input is far shorter, and the cut keeps the saved state below Android's size limit.
- **Add form:** amount text, category, description, date, and whether the user chose the date (D-019). A date that was only the default is not restored; the form uses the new today instead.
- **Edit screen:** the expense as it was loaded, plus the edit fields. It comes back at once.
  - It is then checked against the database.
  - If the expense has been deleted, the screen closes with "That expense no longer exists".
  - Otherwise the stored row becomes the original, and the user's changes are kept.
- **Not stored:** validation errors, `isSaving`, messages, the delete confirmation, and a running delete.
- **Nothing is replayed.** No save, update or delete runs by itself after a restore.
- **Duplicate prevention:** while a new expense is being saved, the `createdAt` of that save is stored as well. After process death, a read-only query (`ExpenseDao.existsWithCreatedAt`) checks whether the insert had committed.
  - If it had, the form is cleared and "Expense saved" is shown, so the same expense cannot be saved twice.
  - If it had not, or the check fails, the input is given back and the user decides.
  - The form is disabled for the moment the check takes.
- **Clearing:** the saved add form is cleared after a successful save, and the saved edit after Save, Cancel or "not found".

**Rejected alternatives:**
- Moving the state into composables with `rememberSaveable`: a larger restructuring of the screens.
- Draft rows in Room or DataStore: heavier, and they would write unfinished financial input to disk.

**Remaining limitations:**
- Saved state lasts only while Android keeps the app's task. It is gone if the user swipes the app away from Recents or force-stops it. It is not designed to survive a device restart. It is not a draft feature.
- An *edit* save that commits just before process death brings the edit screen back with those changes. They are already saved: Save writes the same values again, and Cancel leaves them saved. Nothing is duplicated or lost, but the screen may surprise the user.
- The interrupted-save check identifies the save by its `createdAt` millisecond. Two saves in the same millisecond are impossible from the UI, because a running save blocks the next.
- If that check itself fails (the database cannot be read), the input is given back. A save then could duplicate an expense that had in fact committed. This only happens while the database is failing.
- The saved values stay on the device, in the system's saved state for the task. They are not part of the database or of backups.

**Tested:**
- JVM tests simulate process death with a copy of the handle.
- An instrumented test discards the real `MainActivity`'s ViewModel and recreates the activity.
- On the API 37 emulator, the isolated app was killed for real with `am kill`.
- The complete isolated instrumentation suite is verified on API 24 and API 37, including real activity recreation for process-death recovery.

## D-019 — Refresh the add form's default date when the app resumes
**Status:** Approved by the developer and implemented (2026-11-28). Verified and finalized for commit on 2026-12-18.
**Decision:**
- `ExpenseFormState.dateChosen`:
  - It becomes `true` when the user picks a date, even today's.
  - It is cleared when the form resets after a save.
  - The edit form never uses it.
- `ExpenseViewModel.refreshToday()` re-reads today with the injected clock and time zone and publishes it as `today`. It moves the add form's date to the new today only if:
  - the user has not chosen a date, and
  - no save is running.

  It never changes the edit form: that date belongs to the expense.
- `refreshToday()` is called:
  - from the UI host (`ExpenseRoute` originally, `MoneyTrackerApp` after D-021) on every resume, with `LifecycleEventEffect(ON_RESUME)` (needs Lifecycle 2.7+, D-017);
  - when the date picker opens. Otherwise, after midnight in the foreground, the picker would refuse the new day while saving accepts it.
- The picker's latest date is `latestAllowedDate(today, existingDate)`. Validation uses the same function, and the picker no longer reads the system clock itself.
- Each save also re-reads today, for validation, and publishes it.
- **No timer at midnight:** the date never changes while the user is looking at it.

**Limitations:**
- Suppose the app stays in the foreground past midnight and the user neither leaves it nor opens the picker. The form still shows the previous day, and saving stores that shown date (unchanged behaviour).
- A time-zone change while the app is in the foreground is picked up at the next resume, picker opening or save.
- A chosen date that becomes "in the future" after a move west is kept. Saving then reports it, and the user picks again.

## D-020 — Calculate monthly spending from reactive rows with exact domain arithmetic
**Status:** Accepted by the developer and implemented on `feature/spending-analytics` (2026-12-18).

**Decision:**
- The calculation has a separate `SpendingAnalyticsViewModel`; no chart dependency is added. Its original placement on the single screen was superseded by the dedicated Home/Analytics presentation in D-021, without changing the calculator or Room query.
- A month is `[CalendarMonth.startEpochDay, CalendarMonth.endEpochDayExclusive)`. Room filters by epoch day and explicit currency (`INR`) and emits matching rows whenever the table changes.
- Room deliberately does **not** calculate `SUM(amount_minor)`. SQLite integer SUM can overflow. The domain calculator sums stored `Long` values into `BigInteger`, so even a valid database whose combined total exceeds `Long.MAX_VALUE` remains exact.
- Current-month daily average divides by today's day of month; historical months divide by every calendar day in that month (including 29 February). Division rounds to the nearest paise, half up.
- Category percentage is an integer number of basis points (0.01%), rounded half up. Each category is rounded independently, so displayed shares may differ from exactly 100% by a few hundredths. No `Float` or `Double` is used for an amount, average or displayed percentage.
- Categories sort by total descending. Equal totals use `ExpenseCategory` declaration order, which also determines the highest-category tie. Empty months have no highest category.
- The selected month cannot be after the current local month. On resume, a view of the former current month follows a rollover; deliberate history stays selected unless a time-zone move would make it future.
- Bars are a compact comparison aid, not the data source: every row states its category, exact amount, percentage and transaction count in text and accessibility semantics. Ten stable light colours and ten stable dark colours map by category; meaning never depends on colour.

**Why:** this keeps financial calculations deterministic and testable on API 24, reacts to every existing write path, preserves future multi-currency separation, adds no cost or network path, and avoids an otherwise real database overflow failure.

**Revisit if:** the app adds income, currency selection/conversion, user-configurable month boundaries, or very large imported datasets where streaming every row in a month needs a different exact aggregation strategy.

## D-021 — Use bounded saved state for four peer destinations, not Navigation Compose
**Status:** Accepted by the developer and finalized on `feature/dashboard-navigation` (2026-12-19).

**Decision:**
- Home, Transactions, Analytics and Settings are four peer destinations owned by `AppNavigationViewModel`. The selected enum is persisted in `SavedStateHandle`.
- Add expense is one saved overlay flag; Edit remains the existing `ExpenseViewModel` full-screen state. A destination selection closes Add. No operation is automatically replayed after restoration.
- Back closes Add/Edit, then returns any non-Home primary destination to Home. Selecting peer destinations replaces state, so duplicate destinations and unbounded stack growth are impossible.
- `MainActivity` creates one process-wide Room database and repository and shares the existing expense/analytics ViewModels across every destination.
- AndroidX Navigation Compose is not added. The app has no deep links, nested graphs, typed route arguments or independent destination stacks; an enum plus two saved values fully describes the required navigation state.

**Why:** this meets rotation/process restoration and Android Back requirements with less route plumbing, no new dependency and no risk of constructing duplicate repositories. Navigation Compose becomes valuable only when actual graph complexity appears.

**Revisit if:** automatic transaction review introduces deep links, route arguments, nested review flows, or multiple independent back stacks.

## D-022 — Persist a fixed local appearance preference with SharedPreferences
**Status:** Accepted by the developer and finalized on `feature/dashboard-navigation` (2026-12-19).

**Decision:**
- The app provides System default, Light and Dark choices. One enum name is stored in app-private `SharedPreferences`; an absent or unknown value safely falls back to System.
- DataStore is not added for one synchronous, tiny preference. `ThemePreferenceRepository` keeps storage behind an interface and exposes a `StateFlow`, so a future migration remains localized.
- The Compose theme uses stable finance-oriented teal, restrained gold and neutral surfaces rather than wallpaper-dependent dynamic colour. System default follows system light/dark mode, not system accent colours.
- Typography, shapes and spacing are reusable tokens. Category and destination icons are drawn with native Compose Canvas; no icon, chart or design-system dependency is introduced.
- Edge-to-edge status/navigation icon brightness changes with the selected theme, including an in-app runtime switch.

**Why:** the setting is functional offline, survives process/app restarts, costs ₹0, transmits nothing and avoids a library that would not yet earn its complexity.

**Revisit if:** settings expand into a larger typed/preferences schema, require transactional updates, or need observable cross-process storage.

## D-023 — Detection produces review candidates, never expenses
**Status:** Finalized as `a857070` on `feature/transaction-detection-foundation` (2026-12-19). The later Android adapter is governed by D-025; persistence is still not approved.

**Decision:**
- `TransactionNotificationParser` accepts a structured, Android-independent input and returns exactly one of `Candidate`, `Ambiguous(reason)` or `Unrecognized(reason)`.
- A `TransactionCandidate` is a separate model, not an `Expense`. Its default is `NEEDS_REVIEW`. Successful outgoing notifications are only `POTENTIAL_EXPENSE`; incoming, refund and reversal classifications are `NOT_AN_EXPENSE`; failed/pending are `UNSETTLED`.
- Receipt/post time is separate from actual transaction time and calendar date. Current parsing never substitutes receipt time for either missing value. The analytics calendar date belongs to the later confirmation flow.
- Source package identity and notification-format evidence are separate. Google Pay, PhonePe, Paytm and CRED package names are checked against official Play listings, but every active rule is explicitly `SYNTHETIC_FIXTURES_ONLY`. No bank source is guessed.
- Raw notification text/key is not retained in a result. Authentication-secret, promotion and balance wording is rejected before classification. Amounts use exact paise arithmetic and the existing maximum.

**Why:** notifications are an untrusted, mutable presentation surface. A confident-looking rule is not evidence of settlement, correct category, transaction time or real-source compatibility. Mandatory review prevents uncertain input from silently changing financial records.

**Rejected for this milestone:** active `NotificationListenerService`, notification-access request, SMS ingestion, cloud/AI classification, raw-payload storage, direct Room writes and automatic candidate-to-expense conversion.

**Revisit if:** source-specific, consented and redacted evidence establishes a stable contract and a reviewed persistence/UI design is separately approved. Even then, user confirmation remains the default unless product evidence justifies a narrower safe automation.

## D-024 — Duplicate decisions use an evidence hierarchy
**Status:** Finalized as pure pairwise domain logic in `a857070` (2026-12-19); persistent enforcement is proposed, not implemented.

**Decision:**
- Same hashed notification identity is definite: an unchanged fingerprint is a replay; changed structured fields are an update to the same notification.
- Same source-scoped normalized reference is definite only when amount, currency and direction remain consistent. Conflicting core fields become possible, not definite.
- The same reference across sources is only possible evidence because reference namespaces/equivalence are not verified.
- Without a reference, same amount/currency/direction plus the same known normalized merchant within 10 minutes is possible. It is never automatically merged.
- Matching amount alone is always insufficient. Matching details outside the window remain distinct so legitimate repeated payments survive.
- The detector is side-effect free: it does not insert, update, merge or delete candidates or expenses.

**Why:** false merging loses real financial events and is harder to repair than asking for review. Notification identity is the only direct delivery/update identity in the current input; other clues have different strengths.

**Future atomicity requirement:** a separately approved Room migration should enforce a source/notification-identity unique key and, only for verified reference rules, a source/reference-hash unique key. Ingestion/upsert, duplicate flagging and later confirmation must each use transactions so process death/reconnect cannot bypass idempotency. See `TRANSACTION_DETECTION.md`.

**Revisit if:** verified sources demonstrate globally shared rail references, merchant canonicalization becomes reliable, or user research supports changing the possible-duplicate time window.

## D-025 — Keep the notification listener behind a closed production evidence gate
**Status:** Implemented and approved for finalization on `feature/notification-listener-integration` (2026-12-19).

**Decision:**
- Declare one non-exported `NotificationListenerService`, protected by `BIND_NOTIFICATION_LISTENER_SERVICE`, with no separate sensitive/SMS permission.
- On a posted callback, check connection state, package allowlist and `VERIFIED_REAL_WORLD` format evidence before reading notification extras. Every current profile is `SYNTHETIC_FIXTURES_ONLY`, so production reads no current payment notification title/text.
- Keep the service as an Android adapter only. Bounded fields map to `PaymentNotificationInput`; all classification remains in `TransactionNotificationParser`.
- Dispatch parsing from the API 24+ main-thread callback to one service-owned `Dispatchers.Default` consumer. Bound pending raw snapshots to 32 and hash-only delivery identities to 256; close/cancel both on service destruction.
- Suppress an identical same-identity delivery in memory, but process changed content with the same identity as an update. Do not scan active notification history on connect.
- After disconnection, request rebind only if notification access still appears granted. Revocation or unavailable status makes no rebind request.
- Discard parse results. There is no database, candidate UI or expense write until a separate persistence/review milestone.

**Why:** the user authorized the Android lifecycle boundary but explicitly prohibited treating fictional patterns as real compatibility. Gating before extras makes the current build safer even if a user grants the broad system permission. Bounded memory and service-owned cancellation prevent raw payload accumulation.

**Trade-off:** with no verified profile, enabling access currently detects nothing. After process death, replay suppression is lost. A burst may drop the oldest pending snapshot. These are intentional best-effort behaviors until evidence and persistent idempotency are approved.

**Revisit if:** a source/version/locale format is supported by reviewed, consented evidence and contract tests. Enabling it requires an explicit profile change plus privacy/release review.

## D-026 — Treat notification access as broad system access with affirmative disclosure
**Status:** Implemented and approved for finalization on `feature/notification-listener-integration` (2026-12-19).

**Decision:**
- Settings states that Android can expose titles/text from all apps—not only payment applications—and explains local filtering, no server, no raw storage, no automatic expenses and the current synthetic-only boundary.
- When access is not granted, **Review access** shows a dedicated disclosure. Only **Agree and open settings** launches Android Settings; Back, outside dismissal and **Not now** do not count as consent.
- When granted, **Manage access** goes directly to Settings so the user can revoke. Manual entry remains fully functional for denial/revocation/unavailable state.
- API 30+ tries the component detail destination; every supported version can fall back to the notification-listener list. Unresolvable OEM Settings produces manual instructions rather than a crash.
- The system grant is the source of truth. Status is refreshed on every `ON_RESUME`; no separate local consent flag can become stale.
- The UI warns that some Android 13+ sideloaded installs restrict sensitive settings and says not to bypass that protection unless the build is trusted.

**Why:** notification access is substantially broader than Money Tracker's local source filter and can expose personal/financial information in the background. Clear scope, affirmative action, a denial path and visible revocation are required for informed consent and graceful degradation.

**Release condition:** engineering wording is not final policy approval. Privacy policy, Play listing, Data Safety answers and disclosure must be reviewed together before distribution, and the promoted feature must accurately match the still-limited implementation.

## D-027 — Isolate notification evidence collection in expiring debug-only memory
**Status:** Implemented on `feature/real-world-transaction-validation` (2026-12-19); fictional
emulator controls validated under D-028 on 2026-12-21, with no real-source collection performed.

**Decision:**
- Put the functional sample lab in a shared non-production source directory compiled only into
  `debug` and the debug-derived `isolated` build. Release compiles an inert bridge and no lab
  activity, session/redaction controller or export UI.
- Keep capture disabled on launch. A session requires an explicit start, exactly one allowlisted
  source, a fixed five-minute monotonic deadline and a 20-sample memory bound.
- Reject OTP/PIN/password/CVV/authentication content before state mutation. Automatically redact
  common account/card, phone, UPI/e-mail, reference, long-number and URL identifiers; keep every
  sample unreviewed until a person inspects it.
- Keep only redacted title/body and minimum evidence metadata. Do not retain raw content,
  notification identity, capture time or a hidden recovery copy; do not log or persist session state.
- Export only after all samples are reviewed and the user explicitly chooses a destination through
  Android's document picker. Recheck the session on picker return and clear on expiration, manual
  end, successful export or listener stop.
- Keep synthetic and verified contract fixtures physically separate. Public receipts, SMS, in-app
  history and screenshots do not qualify as Android notification evidence.

**Why:** the production evidence gate cannot be responsibly opened from guessed wording. A narrowly
scoped lab can gather genuine evidence while minimizing the time, sources and identifiers exposed.
Build-source isolation makes the non-production exception independently inspectable.

**Trade-offs:** automatic redaction cannot recognize every person's name or novel identifier, so
manual review remains mandatory. Process death deliberately loses all samples. A five-minute cap may
miss a notification. These false negatives are preferred to persistent or broad collection.

**Release condition:** no source becomes `VERIFIED_REAL_WORLD` without genuine reviewed evidence,
version/locale documentation, positive/negative/update/duplicate contracts and a separate explicit
owner approval. The engineering privacy-policy draft is not legal or Play certification.

## D-028 — Separate Android's grant from the live listener and use a fictional device harness
**Status:** Implemented and emulator-validated on `feature/real-world-transaction-validation`
(2026-12-21), pending developer review.

**Decision:**
- Treat Android notification-access grant state and the current service binding as separate facts.
  A process-local, payload-free monitor starts disconnected, changes only from listener lifecycle
  callbacks and resets on process death. Settings displays both facts rather than implying that an
  enabled grant guarantees live delivery.
- Use a separate Android app, `com.yatha.moneytracker.syntheticpublisher`, for runtime validation.
  Its UI and notifications say synthetic/fictional, it requests only posting permission where the
  platform requires it, and it has no dependency or network permission.
- Permit this publisher only through the already bounded debug/isolated sample-session seam. It is
  never a `PaymentSourceRegistry` production source, never invokes parsing/persistence/expense writes,
  and is absent from the release listener path.
- Preserve the existing API 24 acceptance AVD and validate on new clean AVDs. Use only normal Android
  Settings grant/revoke and Accessibility flows; never script around restricted-settings safeguards.

**Why:** an Android grant can outlive the service process, so one “Enabled” label overstates runtime
readiness. A visibly fictional publisher lets the real platform callback, permission and lifecycle
boundaries be exercised without impersonating Google Pay, making a purchase or exposing personal
notifications.

**Verified:** the complete isolated instrumented suite passed **80/80** on clean API 24 and API 37
AVDs. Both lifecycle paths, revocation clearing/regrant, bounded synthetic capture, secret rejection,
redaction, review/export controls, large text/dark landscape and TalkBack focus/labels were exercised.
The regular acceptance installation was untouched, no expense was created and no source was promoted.

**Still pending:** restricted-settings behavior on an affected OEM build, physical-device speech/focus
quality, and genuine user-consented Google Pay evidence for one known version/locale. These require
separate approval and follow `NOTIFICATION_VALIDATION.md`; they cannot be inferred from the harness.
