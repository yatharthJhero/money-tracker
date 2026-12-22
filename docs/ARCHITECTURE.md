# Architecture

## Principles
- Android-native Kotlin application.
- Local-first data handling.
- Clear separation between UI, domain logic and persistence.
- Avoid premature backend and integrations.
- Zero-investment: free, open-source, on-device only (see `DECISIONS.md` D-005).

## Flow

```text
MainActivity ── MoneyTrackerApp ── Home / Transactions / Analytics / Settings
     │                ├── Add expense / Edit expense overlays
     │                └── bounded AppNavigationViewModel state (D-021)
     ├── ExpenseViewModel ── validation + expense writes
     ├── SpendingAnalyticsViewModel ── current + selected-month exact analytics
     └── ThemeViewModel ── app-private SharedPreferences (D-022)
                              │ suspend + reactive Flow
                              ▼
ExpenseRepository ── maps Expense <-> ExpenseEntity
                              ▼
ExpenseDao (Room) ── SQLite file money_tracker.db (app-private storage)
```

Money calculations, parsing, validation and date conversion are plain Kotlin functions that are unit-tested without Android.

**Implemented so far:** a four-destination dashboard experience, dedicated add/edit surfaces, searchable transactions, local appearance settings, add/list/edit/delete with confirmation, and reactive monthly INR analytics, all backed by one Room database and repository. A separate pure Kotlin transaction-detection foundation classifies fictional structured notification input and assesses duplicates. A minimal Android notification-listener adapter and consent/status UI now wrap that domain boundary, but the production evidence gate rejects every current synthetic-only profile and there is still no persistence or expense-write path.

## Package layout

```text
com.yatha.moneytracker
├── MainActivity.kt     Manual wiring: one database/repository -> shared ViewModels; shows MoneyTrackerApp
├── domain/
│   ├── model/          Expense, ExpenseCategory
│   ├── analytics/      Exact monthly/category aggregation and percentage formatting
│   ├── detection/      Synthetic-only notification parser, candidates, source registry, deduplication
│   ├── money/          RupeeAmountParser; MoneyFormatter (Long/BigInteger paise -> display text)
│   └── time/           CalendarDate and CalendarMonth (API 24-safe calendar values)
├── data/
│   ├── local/          Room: ExpenseEntity, ExpenseDao, MoneyTrackerDatabase, ExpenseMapper
│   ├── preferences/    SharedPreferencesThemeRepository (one app-private appearance value)
│   └── repository/     ExpenseRepository: the only data API the UI layer calls
├── notifications/      Android listener/access adapters, bounded worker, lifecycle and intake gate
└── ui/
    ├── app/            MoneyTrackerApp and bounded AppNavigationViewModel
    ├── home/           Current-month dashboard and recent expenses
    ├── transactions/   Searchable, date-grouped complete expense list
    ├── expense/        ExpenseViewModel, shared form, Add/Edit screens, delete dialog
    ├── analytics/      Dedicated screen, SpendingAnalyticsViewModel and reusable section
    ├── settings/       Appearance, notification-access disclosure/status, privacy and about
    ├── components/     Cards, state panels, transaction rows and native Canvas icons
    └── theme/          Teal/neutral colour schemes, typography, shapes and spacing tokens
```

Rules:
- `domain` has no Android, Room or UI imports. It uses only Kotlin and JDK/Android-runtime primitives (`java.util`, `java.math`, `java.security`).
- Room annotations and `ExpenseEntity` stay inside `data/local`. Outside the data layer, code sees only domain `Expense` objects.
- There is no dependency-injection framework (D-010). `MainActivity` creates one process-wide Room database, one shared repository, and the expense, analytics, navigation and theme ViewModels with explicit factories. No destination creates another database or repository.

## Transaction-detection domain foundation

This branch adds only an offline domain boundary (D-023; full research in `TRANSACTION_DETECTION.md`):

```text
PaymentNotificationInput (ephemeral raw fields)
    -> PaymentSourceRegistry (four identity-verified packages; formats synthetic-only)
    -> TransactionNotificationParser
         -> Candidate / Ambiguous(reason) / Unrecognized(reason)
    -> TransactionDuplicateDetector (pairwise, no mutation)
         -> Definite duplicate / Possible duplicate / Distinct
```

- `PaymentNotificationInput` can represent package, title, text, expanded text, post/receipt time and notification id/key without importing Android classes.
- The parser rejects authentication secrets, promotions, balances, malformed/unsafe amounts and ambiguous classifications before returning a candidate. Money stays a positive `Long` number of paise and is parsed exactly through `RupeeAmountParser`.
- A `TransactionCandidate` contains only normalized minimum fields plus SHA-256 identity/fingerprint values. It is not an `Expense`, its initial review state is `NEEDS_REVIEW`, and only a successful outgoing classification is a potential expense.
- Notification receipt time, actual transaction time and transaction calendar date are separate. Current synthetic patterns know only receipt time; the other fields remain null. The analytics date is chosen/confirmed only when an expense is eventually created.
- Duplicate evidence follows D-024: a notification identity or consistent source-scoped reference can be definite; nearby matching structured details or cross-source references are only possible; amount alone is never enough.
- Domain detection remains Android-independent. The Android service/access classes live in `notifications`, outside `domain`.
- There is no Room entity/migration, raw notification log/store, candidate UI, automatic expense insertion or production-enabled payment profile.

## Notification-listener integration

The Android boundary is deliberately narrower than the system permission (D-025, D-026; detailed in
`NOTIFICATION_LISTENER.md`):

```text
Android NotificationManager
    -> MoneyTrackerNotificationListenerService (system-bound; callbacks on main)
       -> connected-state check
       -> package allowlist
       -> build-variant sample hook
          -> release: inert no-op
          -> debug/isolated: explicit five-minute, one-source redacted lab
       -> VERIFIED_REAL_WORLD profile gate       [all current production profiles stop here]
       -> bounded PostedNotificationSnapshot
       -> 32-item serial background queue
       -> NotificationIntakeCoordinator
          -> 256-entry hash-only replay tracker
          -> TransactionNotificationParser
       -> discarded result (no persistence yet)
```

- Unsupported packages are rejected before extras are touched. Identity-allowlisted but
  synthetic-only profiles are also rejected before title/text extraction in production.
- A future verified profile may copy only title, text and expanded text (2,000 characters each),
  post time, id and key (512 characters). Parsing runs on `Dispatchers.Default`, not the main callback.
- One service-owned `SupervisorJob` and bounded channel define lifetime/backpressure. `onDestroy`
  closes the queue and cancels pending raw snapshots.
- Exact replays are suppressed with identity/content hashes; same-key changed content remains an
  update. This in-memory guarantee resets on process death.
- Disconnect stops intake. Rebind is requested only if system access still appears granted; revocation
  leaves the service disconnected.
- A process-local payload-free connection monitor reports service callbacks independently from the
  Android grant. Settings can therefore distinguish **Enabled + Disconnected** from a live binding;
  this distinction was observed after force-stop/reopen on API 24.
- Settings shows grant and connection state, explains the permission's all-app visibility, requires
  affirmative disclosure before first launch of system Settings, and refreshes grant status on every
  app resume.

### Debug notification-validation lab

The source-set boundary is part of the privacy architecture (D-027):

```text
main listener -> NotificationSampleCapture seam
  release      -> no-op bridge only
  debug/isolated -> app/src/sampleCollection
                    -> SampleCollectionSession (monotonic, 5 minutes, one package, 20 samples)
                    -> secret rejection -> identifier redaction -> in-memory StateFlow
                    -> manual edit/review -> user-chosen document export
```

- Merely opening the lab does not capture. The user selects exactly one allowlisted package and
  explicitly starts a fixed-duration session; there is no broad/all-source option.
- Raw fields exist only in the current callback frame. Secret-bearing content is rejected before
  retention, and only redacted title/body plus non-secret environment metadata enters session state.
- No notification id/key, raw log, database, automatic file, upload, network or background worker is
  used. End, expiration, export and listener shutdown clear the entire session.
- Every retained sample starts unreviewed. Editing reruns safeguards and resets review. Export is
  possible only through Android's document picker after every sample is reviewed, and validity is
  rechecked when the picker returns.
- The lab activity, session controller, redactor and export code are absent from the release source
  graph and manifest. Release unit/artifact inspection verifies the inert boundary.
- This lab produces evidence for review, not candidates or expenses. Current verified fixture sets
  remain empty. See `NOTIFICATION_VALIDATION.md`.

A separate `synthetic-notification-publisher` Android application exists solely as a fictional device
harness. It has no dependency/network path, labels its content synthetic, and can post bounded
payment/identifier/OTP/capacity scenarios. The sample lab may admit its package only while that exact
source is actively selected in a debug-derived session. It is not an allowlisted production payment
profile, is not bundled into the Money Tracker APK and is absent from the release listener path.

## UI layer

- **`ExpenseViewModel`** exposes five `StateFlow`s. Each piece of state is separate, so editing never touches the unfinished add form:
  - `formState: StateFlow<ExpenseFormState>`: the add form. It holds what the user typed, validation errors and `isSaving`. It is a plain `MutableStateFlow`, updated synchronously, which keeps text fields responsive.
  - `editState: StateFlow<EditExpenseState?>`: the expense being edited (`original`) and its own `ExpenseFormState`. `null` means the main screen is shown.
  - `deleteState: StateFlow<DeleteExpenseState?>`: the expense awaiting delete confirmation, plus `isDeleting`.
  - `message: StateFlow<ExpenseMessage?>`: one-off feedback shown in a snackbar, then cleared with `onMessageShown()`. Values: `EXPENSE_SAVED`, `SAVE_FAILED`, `CHANGES_SAVED`, `UPDATE_FAILED`, `EXPENSE_DELETED`, `DELETE_FAILED`, `EXPENSE_NOT_FOUND`.
  - `listState: StateFlow<ExpenseListState>`: `Loading`, `Loaded(expenses)` or `Error`, built from `repository.observeExpenses()` with `stateIn(viewModelScope, WhileSubscribed(5 s))`. It updates automatically after every database change, including edits and deletes.
- **Adding** (`saveExpense()`):
  1. If a save is already running, do nothing. This prevents duplicates, and the Save button is also disabled.
  2. Validate all fields at once (`validateExpenseForm`). If anything is invalid, show the errors and stop.
  3. Set `isSaving = true` synchronously, then save in `viewModelScope`. The expense is built with `id = 0` (Room generates the id), currency `INR`, the trimmed description, the chosen calendar date (`transactionDate`, stored as an epoch day; D-015) and `createdAt = now`.
  4. On success, reset the form (date = today) and report `EXPENSE_SAVED`.
  5. On failure, keep every field as typed, set `isSaving = false`, and report `SAVE_FAILED`. Errors are deliberately not logged, to avoid writing financial details to logs.
- **Editing** (`startEdit(expense)` → `onEdit…Change` → `saveEdit()` / `cancelEdit()`; D-012):
  - `startEdit` fills the edit form from the stored values. The amount is shown as plain input text (`MoneyFormatter.formatForInput`: `12550` → `125.50`, `10000` → `100`), and the date is the transaction's calendar date. It is ignored if an edit is already open.
  - `saveEdit` uses the same `validateExpenseForm` rules and the same duplicate-submission guard (`isSaving`) as adding. It then calls `repository.updateExpense(original.copy(...))`, so the `id` and `createdAt` are kept and no new row is inserted.
  - The date is changed with `Expense.withTransactionDate`. An unchanged date keeps the stored `transactionTimestamp` exactly (including a migrated version-1 value); a new date also sets it to 12:00 UTC on that date. The list re-sorts by itself, because Room's query orders by `transaction_epoch_day DESC, id DESC`.
  - The latest allowed date is the later of today and the expense's own date. An expense dated "today" in India therefore stays editable after the phone moves to a zone where it is still the day before; a newly chosen date still cannot be in the future.
  - Outcomes:
    - Success: close the editor and report `CHANGES_SAVED`.
    - No such row (deleted meanwhile): close the editor and report `EXPENSE_NOT_FOUND`; nothing is inserted.
    - Exception: keep the editor open with the user's changes and report `UPDATE_FAILED`.
  - `cancelEdit` (Cancel button or system Back) discards the changes. It is ignored while saving.
- **Deleting** (`requestDelete(expense)` → `confirmDelete()` / `cancelDelete()`):
  - Nothing is deleted until the user confirms in the dialog.
  - `confirmDelete` sets `isDeleting = true` synchronously, so repeated taps, Cancel and Back are ignored while it runs. It then calls `repository.deleteExpense(id)`, which deletes that one row by primary key.
  - The dialog then closes and the ViewModel reports `EXPENSE_DELETED`, `EXPENSE_NOT_FOUND` or `DELETE_FAILED`.
- **App shell and screens (D-021):** `MoneyTrackerApp` collects the shared flows and renders exactly one of four peer destinations, or the Add/Edit overlay. All leaf composables remain state-in/lambdas-out.
  - Home is the default. Selecting a primary destination replaces the current peer instead of pushing an unbounded back stack. System Back closes Add/Edit first, returns a non-Home destination to Home, then follows normal Android activity behaviour.
  - `AppNavigationViewModel` saves the selected destination and whether Add is open in `SavedStateHandle`, so rotation and process recreation restore the shell. The unfinished add/edit fields remain owned by `ExpenseViewModel` and are not duplicated per screen.
  - `HomeScreen` displays only real repository data: current-month total/count/daily average, up to three category summaries, and the newest five expenses. Its View All and View analytics actions switch destinations.
  - `TransactionsScreen` shows the complete deterministic newest-first list, grouped by calendar date, with an in-memory description/category search. `TransactionCard` preserves exact amounts plus Edit/Delete accessibility labels.
  - `AddExpenseScreen` and `EditExpenseScreen` reuse `ExpenseFormFields`. A successful add closes Add after the saved message; Back keeps the SavedStateHandle-backed draft. Edit cancellation never writes.
  - `AnalyticsScreen` hosts the existing exact monthly section. `SettingsScreen` contains only functional appearance choices and accurate local-first privacy/about information.
  - One shared snackbar host carries write feedback across the app shell. `DeleteExpenseDialog` can be opened from Home or Transactions.
  - `ExpenseFormFields`: category chips form one labelled selectable group and expose radio-button semantics; category/date errors are polite accessibility live regions. Description input can grow to three lines.
  - `EditExpenseScreen` reuses the same form fields (`ExpenseFormFields`), with Cancel and Save changes buttons. Add, transaction, edit and delete titles are accessibility headings.
  - `DeleteExpenseDialog` keeps its details in a vertical scroll container, so the warning and 48 dp action buttons remain reachable with large text.
  - The date picker only allows today or earlier (when editing, also the expense's own date). The limit comes from `latestAllowedDate`, the same function validation uses, with the ViewModel's `today`. Picker values are UTC dates and are only read as such (`CalendarDate.ofUtcMillis`, `NotAfter`), so the device's time zone cannot shift the chosen day.
- **Form rules (add and edit):** amount required (see below); category required; description optional, trimmed, ≤ 200 characters; date ≤ today (when editing: ≤ the later of today and the expense's current date).
- **Process death (D-018):** typed input survives rotation, because the ViewModel survives. It also survives Android stopping the process in the background.
  - After every change, `ExpenseSavedState` copies the add form and any open edit screen into the ViewModel's `SavedStateHandle`, as plain `String`/`Long`/`Boolean` values. `init` restores them.
  - Nothing is saved, updated or deleted automatically after a restore, and the delete confirmation is never restored.
  - A restored edit screen is checked against the database. If the expense is gone, it closes with `EXPENSE_NOT_FOUND`.
  - A new-expense save that was running when the process died is checked with a read-only query (`ExpenseDao.existsWithCreatedAt`). If it had committed, the form is cleared rather than offered again, so it cannot be saved twice.
- **Today's date (D-019):** `ExpenseViewModel.today` is re-read on every resume (`LifecycleEventEffect` in `MoneyTrackerApp`), when the date picker opens, and on every save.
  - The add form's default date follows it unless the user chose a date (`dateChosen`).
  - The edit form's date is never changed.
  - There is no midnight timer.
- **Monthly spending (D-020):** `SpendingAnalyticsViewModel` is separate from expense-entry state. It exposes the user-selected historical `uiState` for Analytics plus an independent `currentMonthState` for Home; both call the same range query and exact calculator.
  - It starts on the current local month. Previous/Next navigate calendar months; Next is disabled on the current month, so the UI never selects a future month.
  - On resume it re-reads today. A user viewing the old current month follows a month rollover; a deliberately selected historical month remains selected. A time-zone move that would make the selection future clamps it to the new current month.
  - Each selection subscribes to `repository.observeExpensesInRange([month start, next month start), "INR")`. Inserts, edits (including date/category/amount changes) and deletes therefore recalculate the summary without a refresh button.
  - `MonthlySpendingCalculator` produces the exact total, transaction count, category totals/counts, highest-spending category, daily average and category percentages. See **Money and dates** for arithmetic and tie rules.
  - `MonthlySpendingSection` is hosted by the dedicated Analytics destination. The month label and navigation have their own rows so they can wrap at large font sizes. Category bars also state category, amount, percentage and count in text and in a merged screen-reader description; colour is never the only signal.
- **Design and appearance (D-022):** static light/dark teal-and-neutral schemes, a deliberate type scale, rounded shapes and `AppSpacing` are applied through `MoneyTrackerTheme`. Critical amount text can shrink within a bounded readable range to keep exact long values on one line. At 150%+ text the global Add FAB becomes compact while retaining an explicit screen-reader label. The selected System/Light/Dark preference is stored in app-private `SharedPreferences`; system status/navigation icon appearance updates with the chosen scheme.
- **Not yet handled:**
  - Saved form state lasts only while Android keeps the app's task. Swiping the app away from Recents or force-stopping it discards it. Other edge cases are listed in D-018.
  - Manual TalkBack and delete-dialog landscape checks are still pending (`TECHNICAL_REVIEW.md` §7).
  - There is no undo after a delete.

## Money and dates

- **Amount input** (`RupeeAmountParser`, D-009):
  - Accepts ASCII digits with an optional `.` and at most 2 decimals; surrounding whitespace is ignored.
  - Converted exactly with `BigDecimal`, never `Float` or `Double`.
  - Rejected with a specific reason: empty, malformed (commas, signs, symbols, exponents, non-ASCII digits), negative, zero, more than 2 decimals, or above ₹99,99,99,999.99.
- **Display** (`MoneyFormatter.format`, D-013): integer arithmetic only. INR is shown as `₹` with Indian grouping (`₹1,23,456.78`). Whole rupees have no decimals (`₹100`, `₹1,00,000`); any other amount shows both paise digits (`₹49.50`, `₹0.01`). Nothing is rounded. This one function is used for rows, the delete dialog and screen-reader labels.
- **Analytics arithmetic** (`MonthlySpendingCalculator`, D-020): each stored amount remains a `Long`, but totals and intermediate products are `BigInteger`. The app never asks SQLite to `SUM(amount_minor)`, because SQLite integer SUM can overflow. Daily averages round to the nearest paise with half-up integer division. Category shares round to the nearest basis point (0.01%) with half-up integer division; independently rounded shares may not add to exactly 100.00%. Equal category totals use `ExpenseCategory` declaration order as a deterministic tie-break. `Float` is used only to draw an already-rounded horizontal bar width, never for money or displayed percentages.
- **Edit-field text** (`MoneyFormatter.formatForInput`): plain digits for the amount field when editing. No symbol or grouping, and no decimals for whole rupees (`10000` → `100`, `12550` → `125.50`). It always parses back to the same paise.
- **Dates** (`CalendarDate`, D-015; details in `docs/TRANSACTION_DATES.md`):
  - A transaction has a **calendar date** with no time and no time zone. It is stored as an **epoch day** (days since 1970-01-01) in `transaction_epoch_day`. Display, editing, sorting and validation all use it, so a time-zone change never moves an expense to another day.
  - `CalendarDate` converts with plain integer arithmetic (proleptic Gregorian; years 1–9999). It rejects days that do not exist (30 Feb, 29 Feb outside leap years). No `java.time` and no desugaring, so it works on API 24.
  - The **only** time-zone-dependent step is finding "today": `CalendarDate.of(now, device zone)`. It is used for the add form's default date and the "not in the future" rule.
  - Display: `CalendarDateFormatter.format` formats the date's UTC midnight with a `DateFormat` set to UTC, in the device's locale.
  - The date picker (Material 3) works in UTC milliseconds: `toUtcMidnightMillis` in, `CalendarDate.ofUtcMillis` (floor division) out.
  - `transaction_date` still exists and keeps every version-1 value unchanged. New manual entries write 12:00 UTC on the chosen date there. It is not used for display or sorting.
  - `created_at` is the real moment of saving.

## Persistence (Room over SQLite)

Database file: `money_tracker.db` in app-private storage. Schema version: **2** (version 1 → 2: `MIGRATION_1_2`, D-015).

Table `expenses`:

| Column | SQLite type | Kotlin (entity) | Notes |
|---|---|---|---|
| `id` | INTEGER PK AUTOINCREMENT | `Long` | Generated by SQLite. `0` in Kotlin means "not saved yet". Ids are never reused after deletion. |
| `amount_minor` | INTEGER NOT NULL | `Long` | Minor units (paise for INR). Never floating point. |
| `currency_code` | TEXT NOT NULL | `String` | ISO 4217 code, stored for every row. |
| `category` | TEXT NOT NULL | `String` | `ExpenseCategory` **name** (e.g. `FOOD`), never the ordinal. |
| `description` | TEXT NOT NULL | `String` | Empty string when absent. |
| `transaction_date` | INTEGER NOT NULL | `Long` (`transactionTimestamp`) | An instant on the transaction's date, epoch milliseconds. Version-1 rows keep their original value (12:00 in the phone's zone at the time). New manual entries: 12:00 UTC on the date. Not used for display or sorting. |
| `created_at` | INTEGER NOT NULL | `Long` | When it was recorded in the app, epoch milliseconds. |
| `transaction_epoch_day` | INTEGER NOT NULL DEFAULT 0 | `Long` (domain: `CalendarDate`) | **Version 2.** The transaction's calendar date as days since 1970-01-01; the source of truth for the date. The `DEFAULT 0` exists only because SQLite needs one to add a NOT NULL column; Room always writes the real value. |

Index: `index_expenses_transaction_epoch_day_id` on (`transaction_epoch_day`, `id`), for the list order.

Behaviour:
- **Ordering:** `observeExpenses()` returns the latest calendar date first (`transaction_epoch_day DESC`); ties are broken by `id` descending (most recently inserted first). Because `id` is unique, the order is deterministic, and it never depends on the time zone an expense was entered in.
- **Monthly range:** `observeExpensesInRange()` returns rows for one explicit currency where `transaction_epoch_day >= start` and `< end`. The exclusive upper bound makes adjacent months non-overlapping. It returns rows, not an SQL aggregate; the domain layer sums them exactly.
- **Insert:** `ExpenseRepository.addExpense` requires `id == 0` and returns the generated id. Inserting an existing id fails rather than overwriting.
- **Update / delete:** these return `false` when no row has that id. The UI uses them to edit and delete; the ViewModel reports a missing row as `EXPENSE_NOT_FOUND`. `update` replaces every column of the row with that `id`, so callers must pass the original `createdAt`.
- **Validation:** `Expense` rejects non-positive amounts on both write and read. An unknown stored category, or an epoch day outside years 1–9999, makes `toDomain()` throw rather than silently changing data; the UI then shows "Couldn't load your expenses."
- **Not validated yet:** currency codes are stored as given; they are not checked against ISO 4217.

### Schema changes and migrations
- The schema JSON for every version is exported to `app/schemas/` by the Room Gradle plugin. **Commit these files.**
- Destructive migration is **not** enabled. If the version number increases without a migration, Room throws at startup instead of deleting user data.
- To change the schema:
  1. Bump `version` in `MoneyTrackerDatabase`.
  2. Add an `AutoMigration` or a manual `Migration`, and register it in `MoneyTrackerDatabase.create` (the one place the app opens the database).
  3. Extend `MigrationTest`. It builds an old-version file from the committed schema JSON and opens it through `MoneyTrackerDatabase.create`. Room then checks the migrated schema against the entities and throws on any difference. (`MigrationTestHelper` from `room-testing` cannot run in this project yet; see D-015.)
- **Migration 1 → 2** (`Migrations.kt`): adds `transaction_epoch_day`, fills it with `floorDiv(transaction_date, 86 400 000)` (the UTC date of the stored instant), and adds the index. One transaction; no existing value changes. Assumption and limitation: see D-015 and `docs/TRANSACTION_DATES.md` §6.
- Renaming or removing an `ExpenseCategory` constant requires a migration that rewrites stored `category` values. It also needs a new label in `ExpenseCategory.labelRes()`; the compiler enforces that.

## Transaction data rules
- Store amounts as integer paise (`Long`), not `Float` or `Double`.
- Store currency explicitly (initial default may be INR, but do not silently assume all future data is INR).
- Keep transaction date/time and creation/import metadata distinct where needed.
- Design duplicate handling before adding import sources.
- Preserve user corrections.

## Testing layout
- `app/src/test/` (JVM, no device):
  - The domain model, parser, formatters, `CalendarDate` (checked against `java.time` for every date from year 1 to 9999, and against the JDK calendar in every time zone), the date picker's selectable-dates rule, form validation and mapper.
  - Transaction detection uses fictional fixtures only: exact/grouped amounts, merchant/reference extraction, every status/direction, balance/promotion/secret rejection, ambiguity, source allowlisting, replay/update/reference/near-match duplicate rules and legitimate repeated payments.
  - `TransactionDateTimeZoneTest`: how version-1 values behaved, and exactly which legacy values the migration's conversion can and cannot recover.
  - `ExpenseViewModel` with a `FakeExpenseDao` behind the real `ExpenseRepository`. The fake can delay or fail inserts, updates and deletes (one-shot failures, gates for in-flight writes), and records every call.
  - `CalendarMonth`, `MonthlySpendingCalculator`, `PercentageFormatter`, aggregate `MoneyFormatter`, and `SpendingAnalyticsViewModel`: month/leap/year boundaries, current versus historical averages, rounding, deterministic ties, currency isolation, totals beyond `Long`, historical selection independent from Home, and reactive add/edit/delete.
  - `AppNavigationViewModel` checks bounded Back semantics and SavedState restoration; `ThemeViewModel` checks preference forwarding.
  - `testing/MainDispatcherRule` swaps `Dispatchers.Main` for a test dispatcher (`kotlinx-coroutines-test`).
- `app/src/testDebug/` exercises debug-only collection activation, one-source restriction, automatic
  expiration/clearing, capacity, secret rejection, pre-retention redaction, manual review/edit and
  explicit redacted export. `app/src/testRelease/` proves the release bridge never accepts content.
- Source-specific contract fixtures are test-only. Synthetic Google Pay fixtures and the empty
  verified collection are physically separate, with complete evidence/locale/version/limitation
  metadata. No synthetic case can production-enable a profile.
- `app/src/androidTest/` (emulator or device). These run against the **isolated** build type, application ID `com.yatha.moneytracker.isolated` (D-014). Gradle installs and uninstalls only that app, never the real `com.yatha.moneytracker`. Run them with `gradlew.bat connectedIsolatedAndroidTest`.
  - Room DAO and repository tests on `Room.inMemoryDatabaseBuilder`.
  - `MigrationTest`: version 1 → 2 on a separate database file (`migration-test.db`) inside the isolated app, with synthetic legacy rows from many time zones. It asserts that the app is the isolated one before it runs.
  - `TransactionDateScreenTest`: dates on screen and through the real date picker when the default time zone changes (only the test process's default; the emulator setting is not touched).
  - Compose UI tests (`ExpenseScreenTest` for adding and listing, `ExpenseManagementScreenTest` for editing and deleting), both of the stateless screen and of the real ViewModel with an in-memory database. `AccessibilityAndResponsiveScreenTest` checks a 320 dp row at 100%, 150% and 200% font scale, the maximum amount, a 200-character description, headings, radio semantics, live errors, scrolling and 48 dp action targets. They never touch real user data.
  - `MonthlySpendingSectionTest` checks loaded and empty analytics, disabled future navigation, exact text, category screen-reader descriptions, 48 dp controls, dark theme, 320 dp width and 200% font scale. `ExpenseDaoTest` checks the real SQLite month/currency query and its reactive invalidation.
  - `DashboardNavigationScreenTest` checks all four destinations, Back behaviour, dedicated Add/draft preservation, dashboard/Analytics parity, reactive changes, recent ordering, search, explicit themes, headings, 48 dp navigation targets and a 320 dp/200% layout. `ProcessDeathRestorationTest` covers real-activity restoration of the selected destination as well as add/edit drafts.
  - The expense-management suite was previously verified on API 24 and API 37. The dashboard-extended suite is verified on the dedicated Medium Phone API 37 AVD; dashboard instrumentation on API 24 remains pending so the acceptance device's regular saved data is not disturbed.

## Privacy
- Collect the minimum data needed.
- No bank credentials, UPI PINs, OTPs or CVVs.
- No network transmission of financial data by default. The app declares no `INTERNET` permission.
- The expense database is excluded from Android cloud backup (D-007).
- Save failures are not logged, so amounts and descriptions never reach logcat.
- Explain permissions before requesting them.
- The optional sample lab is non-production, disabled by default, one-source/short-lived and
  memory-only; it requires a second explicit action before user-chosen export. It must never be used
  on a personal device without approval. See `PRIVACY_POLICY_DRAFT.md`.
