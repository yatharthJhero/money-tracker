# Progress log

## 2026-11-26
- [x] Developer profile recorded: intermediate, Windows, Kotlin, students and working professionals, 15–25 hours/week.
- [x] Decision made to start coding while running lightweight validation in parallel.
- [x] Starter documentation prepared.
- [ ] GitHub repository created.
- [ ] Android Studio project created and run.
- [ ] First feature implemented.

## 2026-11-27
- [x] GitHub repository `yatharthJhero/money-tracker` exists; history preserved (`0eaffe5`, `4396ffc`).
- [x] Android Studio project (Empty Activity, Compose) created: package `com.yatha.moneytracker`, minSdk 24, targetSdk 37.
- [x] Android project and documentation consolidated into this single repository, stored outside OneDrive.
- [x] Pre-repository planning notes archived verbatim in `docs/planning/`.
- [x] Verified in the consolidated location: `gradlew.bat assembleDebug testDebugUnitTest` — BUILD SUCCESSFUL; 1 unit test (template `ExampleUnitTest`) passed, 0 failed.
- Toolchain at this point: AGP 9.5.3, Gradle 9.6.0, Kotlin 2.2.10, Compose BOM 2026.02.01, Android Studio bundled JDK (JBR) 25.
- [ ] App launched on an emulator or device from the consolidated location (manual check pending).

## 2026-11-28 — Room persistence (branch `feature/room-persistence`)
- [x] Baseline re-verified before changes: the domain model from commit `2c12d98` (`Expense`, `ExpenseCategory`) passes. `gradlew.bat :app:testDebugUnitTest --rerun` gave 7/7 passing (`ExampleUnitTest` 1, `ExpenseTest` 6).
- [x] Zero-investment constraint recorded as D-005.
- [x] Room **2.8.5** and KSP **2.3.6** added through the version catalog, plus the `androidx.room` Gradle plugin for schema export (D-006).
  - The Kotlin Gradle plugin and compiler remain **2.2.10**, and the runtime `kotlin-stdlib` remains 2.2.10. Checked with `buildEnvironment` and the `kotlinCompilerClasspath` and `debugRuntimeClasspath` dependency reports.
  - No existing dependency version was changed.
- [x] Room data layer implemented in `data/local/` (`ExpenseEntity`, `ExpenseDao`, `MoneyTrackerDatabase`, `ExpenseMapper`) and `data/repository/` (`ExpenseRepository`).
  - Covers insert, read, update and delete, plus a `Flow` list ordered by `transaction_date DESC, id DESC`.
  - No destructive migration fallback.
- [x] Schema version 1 exported to `app/schemas/com.yatha.moneytracker.data.local.MoneyTrackerDatabase/1.json`.
- [x] Database excluded from Android cloud backup (D-007, awaiting developer confirmation).
- [x] Verified with `gradlew.bat assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug`: BUILD SUCCESSFUL.
  - JVM unit tests: **18/18 passed** (`ExampleUnitTest` 1, `ExpenseTest` 6, `ExpenseMapperTest` 11).
  - Instrumented tests on the `Pixel_7` AVD (API 37): **24/24 passed** (`ExampleInstrumentedTest` 1, `ExpenseDaoTest` 13, `ExpenseRepositoryTest` 10).
  - Lint: 0 errors, 16 warnings. All 16 are on pre-existing template content: newer versions available for existing dependencies, unused template colours, a redundant manifest label, and a lifecycle lint-jar notice.
- [x] Mutation check: three deliberate bugs, each caught by the tests, then reverted.
  - Swapping `transactionDate`/`createdAt` in the mapper: caught.
  - Storing the category ordinal: caught.
  - Reversing the sort order: caught.
- [ ] Instrumented tests have only been run on API 37, not on a minSdk 24 device or emulator.
- [ ] Cloud-backup exclusion not exercised on a device (only validated by lint).
- [ ] Persistence is not yet used by any screen or ViewModel.

## 2026-11-28 — Room milestone committed; expense entry (branch `feature/expense-entry`)
- [x] D-007 accepted by the developer.
- [x] Room milestone re-verified, then committed as `4e7ff03` ("feat: implement local expense persistence with Room") and pushed to `origin/feature/room-persistence`.
  - Re-verification: build OK, JVM 18/18, instrumented 24/24, lint 0 errors.
  - Not merged into `main`.
- [x] Branch `feature/expense-entry` created from `4e7ff03`.
- [x] Money input parsing: `RupeeAmountParser` (text → paise, `BigDecimal`, no floating point, ₹99,99,99,999.99 cap; D-009) and `MoneyFormatter` (paise → `₹1,23,456.78`).
- [x] Dates: `CalendarDate` (API 24-safe). The chosen date is stored as 12:00 local time (D-008).
- [x] `ExpenseViewModel` with `StateFlow` form and list state, `viewModelScope`, validation, duplicate-save guard, keep-input-on-failure, and manual wiring in `MainActivity` (D-010).
- [x] Compose screen replaces the template greeting:
  - Amount (₹, INR) and category chips.
  - Optional description with a counter.
  - Date picker (today or earlier).
  - Save button with a progress state, and snackbar feedback.
  - Transaction list (`LazyColumn`, keys = expense id) with an empty state.
- [x] Dependencies:
  - Explicit `lifecycle-viewmodel-ktx` and `lifecycle-runtime-compose`, which were already resolved to 2.9.4.
  - Test-only `kotlinx-coroutines-test` 1.9.0.
  - Test-only upgrade to Espresso 3.7.0 / ext.junit 1.3.0, needed for Compose UI tests on API 34+ (D-011).
  - App runtime versions unchanged (checked with dependency reports).
- [x] Verified with `gradlew.bat assembleDebug :app:testDebugUnitTest --rerun :app:connectedDebugAndroidTest :app:lintDebug --rerun`: BUILD SUCCESSFUL.
  - JVM unit tests: **72/72 passed**: `ExampleUnitTest` 1, `ExpenseTest` 6, `ExpenseMapperTest` 11, `RupeeAmountParserTest` 15, `MoneyFormatterTest` 5, `CalendarDateTest` 9, `ExpenseFormValidationTest` 9, `ExpenseViewModelTest` 16.
  - Instrumented tests on the `Pixel_7` AVD (API 37): **30/30 passed**: `ExampleInstrumentedTest` 1, `ExpenseDaoTest` 13, `ExpenseRepositoryTest` 10, `ExpenseScreenTest` 6.
  - Lint: 0 errors, 17 warnings (dependency-version notices, unused template colours, a redundant manifest label, a lifecycle lint-jar notice).
- [x] `ExpenseScreenTest` stability:
  - One run failed: the Save tap missed while the soft keyboard was open.
  - The test now scrolls each control into view before interacting.
  - It then passed 3 consecutive isolated runs, plus the final full run.
- [x] Mutation check: six deliberate bugs, all caught by JVM tests (21 failures), then reverted.
  - Allowing 3 decimal places; removing the duplicate-save guard; wiping input on a failed save.
  - Storing midnight instead of noon; using Western instead of Indian digit grouping; treating today as a future date.
- [x] Emulator check by Claude, driving the installed debug app through `adb` (synthetic test data; app data cleared afterwards):
  - Empty-form validation messages.
  - Saved ₹125.50 / Food / description: form cleared, "Expense saved." shown, row displayed.
  - Date picker disables future days; saved ₹40 / Transport dated 25 Nov; list ordered newest transaction first.
  - After `am force-stop` and a cold relaunch, all expenses were still listed (persistence verified).
  - A rapid double tap on Save created exactly one expense.
- [ ] Not yet checked by the developer by hand. Not checked: screen rotation, a minSdk 24 device or emulator, dark theme, large font sizes, TalkBack.
- [ ] Expense-entry work is not committed yet (awaiting developer approval).

## 2026-11-28 — Expense entry: developer manual testing and final verification
- [x] Manual checklist completed by the developer by hand. All 10 items PASS:
  1. Application launch
  2. Empty-form validation
  3. Invalid-amount validation: **zero** and **three decimal places** only. Other invalid inputs (negative, malformed, too large) were **not** tested by hand; they are covered by automated tests below.
  4. First expense saved
  5. Second expense saved
  6. Transaction ordering (newest first)
  7. Data persistence (after closing and reopening the app)
  8. Screen rotation
  9. Dark mode
  10. Overall user experience
- [x] More automated tests for invalid amounts, and for invalid submissions not creating database records:
  - `RupeeAmountParserTest` (+5 tests):
    - negative edge cases (`-0`, `-1.005`, `- 5`, U+2212 minus);
    - whitespace inside the number;
    - other digit and separator characters (full-width digits, `100/-`, `12,50`);
    - 3 decimal places just above the maximum;
    - inputs of up to 1,000 digits that would overflow a `Long`.
  - `ExpenseViewModelTest` (+1): 18 invalid inputs covering negative, malformed, zero, blank, too many decimals and too large values. Each is rejected with the right error, the typed text is kept, and the DAO receives **0** insert calls.
  - `ExpenseScreenTest` (+1, instrumented): real UI → real ViewModel → in-memory Room database. Negative, malformed, 3-decimal, zero and `92233720368547758.08` inputs each show the right error, and the database holds **0** rows afterwards.
- [x] Verified with `gradlew.bat assembleDebug :app:testDebugUnitTest --rerun :app:connectedDebugAndroidTest :app:lintDebug --rerun`: BUILD SUCCESSFUL.
  - JVM unit tests: **78/78 passed**: `ExampleUnitTest` 1, `ExpenseTest` 6, `ExpenseMapperTest` 11, `RupeeAmountParserTest` 20, `MoneyFormatterTest` 5, `CalendarDateTest` 9, `ExpenseFormValidationTest` 9, `ExpenseViewModelTest` 17.
  - Instrumented tests on the `Pixel_7` AVD (API 37): **31/31 passed**: `ExampleInstrumentedTest` 1, `ExpenseDaoTest` 13, `ExpenseRepositoryTest` 10, `ExpenseScreenTest` 7.
  - Lint: 0 errors, 17 warnings. These are the same 17 as before: 8 dependency-version notices, 7 unused template colours, a redundant manifest label, and a lifecycle lint-jar notice.
- [ ] Still not checked: a minSdk 24 device or emulator, large font sizes, TalkBack.

## 2026-11-28 — Expense entry committed; expense management (branch `feature/expense-management`)
- [x] Expense entry committed as `3937935` ("feat: add expense entry screen and transaction list") and pushed to `origin/feature/expense-entry`. Not merged into `main`.
- [x] Branch `feature/expense-management` created from `3937935`.
- [x] **Edit an expense** (D-012):
  - Each transaction row has an **Edit** button.
  - It opens a full-screen form pre-filled with the amount (`125.50`, or `100` for whole rupees), category, description and date.
  - The form uses the same validation as adding. It has Save changes and Cancel; system Back acts as Cancel.
  - Saving updates the existing row: same `id` and `createdAt`, no insert. The list re-sorts after a date change.
  - Duplicate taps are ignored while saving.
  - A failed save keeps the changes and offers a retry; a missing row is reported as "That expense no longer exists".
  - The unfinished add form is preserved through opening, saving and cancelling an edit.
- [x] **Delete an expense**:
  - Each row has a **Delete** button.
  - It opens a confirmation dialog showing the amount, category, date and description, with Cancel and Delete.
  - Only that row is deleted, by id.
  - Repeated confirms, Cancel and Back are ignored while deleting.
  - Feedback is specific: "Expense deleted.", "Couldn't delete the expense. It has not been removed.", or "That expense no longer exists…".
- [x] `MoneyFormatter.formatForInput` (paise → editable text), with a round-trip test through `RupeeAmountParser` for 2,007 values.
- [x] No new dependencies, no schema change, no new permissions.
- [x] Verified with `gradlew.bat assembleDebug :app:testDebugUnitTest --rerun :app:connectedDebugAndroidTest :app:lintDebug --rerun`: BUILD SUCCESSFUL.
  - JVM unit tests: **101/101 passed**: `ExampleUnitTest` 1, `ExpenseTest` 6, `ExpenseMapperTest` 11, `RupeeAmountParserTest` 20, `MoneyFormatterTest` 8, `CalendarDateTest` 9, `ExpenseFormValidationTest` 9, `ExpenseViewModelTest` 37.
  - Instrumented tests on the `Pixel_7` AVD (API 37): **40/40 passed**: `ExampleInstrumentedTest` 1, `ExpenseDaoTest` 13, `ExpenseRepositoryTest` 10, `ExpenseScreenTest` 7, `ExpenseManagementScreenTest` 9.
  - `ExpenseManagementScreenTest` also passed 2 further isolated runs (9/9 each).
  - Lint: 0 errors, 17 warnings. These are the same 17 as before; none come from the new code.
- [x] Mutation check: eight deliberate bugs in `ExpenseViewModel`, each caught by at least one JVM test, then reverted. The file was confirmed byte-identical afterwards.
  - Inserting instead of updating; overwriting `createdAt`; removing the save-edit guard; removing the confirm-delete guard.
  - `startEdit` wiping the add form; always using noon on edit; allowing cancel while saving; deleting the wrong id.
- [x] Emulator check by Claude, driving the installed debug app through `adb` (synthetic data; app data cleared afterwards). Dark theme was active.
  - The rows show Edit and Delete.
  - The edit screen is pre-filled.
  - Cancel returns to the list with its scroll position kept.
  - The delete dialog shows the details.
  - Confirming removes only that expense and shows "Expense deleted.".
- [ ] Not yet checked by the developer by hand. Not checked: TalkBack reading of the row buttons, large font sizes, light theme for the new screens, a minSdk 24 device.
- [ ] Not committed (awaiting developer approval).
- [ ] Item C of the request ("Improve monetary amount display") was cut off in the instructions received, so it is not implemented yet. (Done later the same day; see the next entry.)

## 2026-11-28 — Amount display, test isolation, date investigation (branch `feature/expense-management`, uncommitted)
- [x] D-012 approved by the developer; status set to Accepted.
- [x] **Data-loss incident recorded.** Earlier `connectedDebugAndroidTest` runs uninstalled `com.yatha.moneytracker` on the emulator; Gradle does this after every instrumented run. A `pm clear` after Claude's adb check also cleared its data. Together these deleted the expenses the developer had entered for manual testing. Neither can be undone.
  - The app was not installed on the emulator when this session began, so no further data was at risk.
- [x] **Test isolation (D-014).** Instrumented tests now target the `isolated` build type (`com.yatha.moneytracker.isolated`, launcher name "Money Tracker (test)").
  - The `--info` log of the verification run shows that only `com.yatha.moneytracker.isolated` and `com.yatha.moneytracker.isolated.test` were installed and uninstalled.
  - `ExampleInstrumentedTest` now fails if the tests ever target the real app ID.
  - JVM unit tests stay on debug via `android.onlyEnableUnitTestForTheTestedBuildType=false`.
- [x] **Amount display (D-013).** Whole rupees have no decimals (`₹100`, `₹250`, `₹1,00,000`); amounts with paise show both digits (`₹49.50`, `₹199.99`, `₹0.01`).
  - The rule applies to transaction rows, the delete dialog and screen-reader labels through `MoneyFormatter.format`.
  - Edit text stays plain digits (`100`, `49.50`, `100000`).
  - Input rules, `Long` paise storage and integer-only arithmetic are unchanged.
- [x] Tests added or updated:
  - `MoneyFormatterTest` 8 → 13:
    - the required examples;
    - paise always shown with 2 digits;
    - exactness: the display text, without `₹` and commas, parses back to the same paise for 20,013 amounts up to the maximum;
    - display shape;
    - edit text contains only characters the parser accepts.
  - `ExpenseViewModelTest` +1: editing without changes restores and saves the exact paise for 8 amounts, from `0.01` to the maximum.
  - `ExpenseManagementScreenTest` +1: `₹1,00,000` is shown without decimals in the row, the screen-reader labels and the delete dialog; the edit field shows `100000`; saving unchanged keeps the record identical. The `₹150.00` / `₹40.00` expectations became `₹150` / `₹40`.
- [x] Formatter mutation check: three deliberate bugs, all caught, then reverted. The file was confirmed byte-identical.
  - No zero padding; hiding single-digit paise; always showing two decimals.
- [x] **Date investigation (Part D)**: `docs/TRANSACTION_DATES.md`, `TransactionDateTimeZoneTest` (8 JVM tests over every region zone and every day of 2026), and an independent Python/IANA cross-check.
  - Noon survives every daylight-saving change within a zone.
  - Dates shift by a day after moves of 12 h or more (e.g. India → Los Angeles shows 27 Nov for a 28 Nov expense).
  - The original date can be recovered exactly from existing rows for entries made at offsets in (−12:00, +12:00].
  - Proposal D-015 (epoch day + migration): **not implemented**, awaiting approval.
- [x] Emulator check by Claude on the **isolated** app only. The script refuses to act unless `com.yatha.moneytracker.isolated` is in the foreground.
  - Saved ₹100 and ₹49.50: rows show `₹100` and `₹49.50`.
  - The delete dialog shows `₹100`; the edit field shows `100`.
  - The isolated app was uninstalled by the following Gradle test run.
- [x] Verified with `gradlew.bat --info assembleDebug :app:testDebugUnitTest --rerun :app:connectedIsolatedAndroidTest :app:lintDebug --rerun`: BUILD SUCCESSFUL.
  - JVM unit tests: **115/115 passed**: `ExampleUnitTest` 1, `ExpenseTest` 6, `ExpenseMapperTest` 11, `RupeeAmountParserTest` 20, `MoneyFormatterTest` 13, `CalendarDateTest` 9, `TransactionDateTimeZoneTest` 8, `ExpenseFormValidationTest` 9, `ExpenseViewModelTest` 38.
  - Instrumented tests on the `Pixel_7` AVD (API 37), isolated app: **41/41 passed**: `ExampleInstrumentedTest` 1, `ExpenseDaoTest` 13, `ExpenseRepositoryTest` 10, `ExpenseScreenTest` 7, `ExpenseManagementScreenTest` 10.
  - Lint: 0 errors, 17 warnings, the same 17 as before.
- [ ] Not committed (the developer asked for no commit or push yet).
- [ ] Still not checked by the developer by hand: edit/delete and the new amount display, TalkBack, large fonts, light theme, a minSdk 24 device.

## 2026-11-28 — Transaction dates: epoch day and schema version 2 (branch `feature/expense-management`, uncommitted)
- [x] Developer decisions recorded: D-014 Accepted; D-015 approved in principle, subject to migration safeguards; `room-testing` 2.8.5 approved (test only, ₹0).
- [x] **Calendar dates (D-015).**
  - `transaction_epoch_day` is the source of truth for display, editing, sorting and validation.
  - "Today" is the device's local date.
  - The date picker's UTC values are read only as UTC dates.
  - `CalendarDate` uses integer arithmetic, works on minSdk 24 without desugaring, and rejects invalid days.
  - New `CalendarDateFormatter` formats in UTC.
- [x] **Database version 2** with `MIGRATION_1_2`:
  - adds the column, backfills `floorDiv(transaction_date, 86 400 000)`, and adds an index;
  - one transaction, no destructive fallback;
  - every existing value preserved;
  - schema `app/schemas/.../2.json` exported (`1.json` unchanged).
- [x] **Edit rule:** the latest allowed date is the later of today and the expense's own date. Found while testing: after moving west, an expense dated today in India was otherwise "in the future" and could not be saved.
- [x] **Migration ambiguity re-examined** (task 2). The earlier claim that uncertain legacy rows are "detectable" was wrong and has been corrected in `TRANSACTION_DATES.md` §6 and D-015:
  - Different dates entered in different zones give identical stored values (28 Nov Auckland = 27 Nov Pago Pago).
  - Exact for entries made above −12:00 and up to +12:00 (all Indian entries).
  - Entries made above +12:00 come out one day early; entries at −12:00 one day late.
  - The policy for those rows is recorded as **D-016 (open)**.
- [x] `room-testing` tried and removed again: `MigrationTestHelper` fails with `AbstractMethodError`, because it needs `kotlinx-serialization` 1.8 and the app ships 1.7.3. `gradle/libs.versions.toml` and `app/build.gradle.kts` are back to their earlier dependencies. `MigrationTest` uses the committed `1.json` and the app's own `MoneyTrackerDatabase.create` instead.
- [x] Tests added or updated:
  - **JVM** (115 → 145):
    - `CalendarDateTest` 9 → 15: `java.time` agreement for years 1–9999; JDK calendar in every zone through 2026; DST days; picker conversions; leap/month/year ends; invalid dates.
    - `CalendarDateFormatterTest` 4 (new).
    - `DatePickerSelectableDatesTest` 3 (new).
    - `TransactionDateTimeZoneTest` 8 → 12: legacy conversion exactness, collision pairs, early/late cases, `created_at` cannot help.
    - `ExpenseTest` 6 → 9.
    - `ExpenseMapperTest` 11 → 14.
    - `ExpenseViewModelTest` 38 → 45: dates in every zone; after a zone change; edit date limit; calendar order; month/year ends and leap days; today on DST days.
  - **Instrumented** (41 → 53):
    - `ExpenseDaoTest` 13 → 15: order follows the epoch day, not the timestamp; both stored exactly.
    - `MigrationTest` 7 (new). Synthetic version-1 rows from India, UTC, Los Angeles, New York, São Paulo, Honolulu, Pago Pago, Fiji, Auckland, Chatham, Tongatapu, Kiritimati and Etc/GMT+12, plus pre-1970 dates, month/year ends, a leap day, the maximum amount and a deleted id. It checks:
      - every value preserved;
      - exact dates for (−12, +12];
      - one day early above +12;
      - SQL floor division for extreme values (including `Long.MIN_VALUE`);
      - the app's builder upgrades the file and shows the same expenses;
      - the migrated schema is identical to a fresh install;
      - without the migration, Room refuses to open and the file is untouched.
    - `TransactionDateScreenTest` 3 (new): dates on screen and through the real date picker in extreme default zones; editing after moving west.
    - `ExpenseRepositoryTest`, `ExpenseScreenTest`, `ExpenseManagementScreenTest` updated for `CalendarDate`.
- [x] **Mutation checks.** Deliberate bugs were planted in groups, the tests run, then the source restored. Each restore was checked byte-identical by SHA-256.
  - JVM group: 16 failures across 6 classes. The bugs:
    - formatter not in UTC;
    - picker rule in the local zone;
    - raw offset instead of DST;
    - century leap-year rule removed;
    - edit limited to today;
    - new date keeps the old timestamp.
  - Device group 1: 6 failures (`MigrationTest` 4, `ExpenseDaoTest` 1, `TransactionDateScreenTest` 1). The bugs:
    - SQL truncation instead of floor;
    - sorting by `transaction_date`;
    - edit limited to today.
  - Device group 2: 10 failures. The bugs:
    - migration without the index: all 7 `MigrationTest` tests, via Room's schema validation;
    - formatter not in UTC: all 3 `TransactionDateScreenTest` tests.
- [x] **On-device upgrade, isolated app only:**
  1. A version-1 build of `com.yatha.moneytracker.isolated` was installed and ₹100 Rent, ₹49.50 Food and ₹0.01 Other were entered through its UI on 28 Nov 2026 (IST).
  2. A copy of its database was taken, then the version-2 build was installed over it with `adb install -r`.
  3. Results:
     - All 3 rows had identical `id`, amount, currency, category, description, `transaction_date` and `created_at`.
     - `transaction_epoch_day` was 20785 (28 Nov 2026) for each; user_version 1 → 2; the index was present.
     - Screen-reader labels were identical before and after ("₹100, Rent, Nov 28, 2026" etc.).
  4. The first post-upgrade capture listed one row only because the list had not been scrolled; after scrolling, all three matched.
- [x] **Regular app untouched.** `pm list packages` showed no `com.yatha.moneytracker` before or after every run. The `--info` log of the final run shows only `com.yatha.moneytracker.isolated` and `.isolated.test` installed and uninstalled. The emulator's time-zone setting was never changed; tests change only the test process's default zone.
- [x] Verified with `ANDROID_SERIAL=emulator-5554 gradlew.bat --info assembleDebug :app:testDebugUnitTest --rerun :app:connectedIsolatedAndroidTest :app:lintDebug --rerun`: **BUILD SUCCESSFUL in 4m 4s**.
  - JVM unit tests: **145/145 passed**: `ExampleUnitTest` 1, `ExpenseMapperTest` 14, `ExpenseTest` 9, `MoneyFormatterTest` 13, `RupeeAmountParserTest` 20, `CalendarDateFormatterTest` 4, `CalendarDateTest` 15, `TransactionDateTimeZoneTest` 12, `DatePickerSelectableDatesTest` 3, `ExpenseFormValidationTest` 9, `ExpenseViewModelTest` 45.
  - Instrumented tests on the `Pixel_7` AVD (API 37), isolated app: **53/53 passed**: `ExampleInstrumentedTest` 1, `ExpenseDaoTest` 15, `MigrationTest` 7, `ExpenseRepositoryTest` 10, `ExpenseManagementScreenTest` 10, `ExpenseScreenTest` 7, `TransactionDateScreenTest` 3.
  - Lint: 0 errors, 17 warnings: the same 17 as before (7 unused template colours, 8 dependency-version notices, 1 redundant label, 1 obsolete library lint check).
- [ ] **D-016 open:** the policy for legacy dates in the uncertain window. Before installing version 2 over the regular installation, run the read-only check in `TRANSACTION_DATES.md` §7.
- [ ] Regular installation not upgraded (it is not installed on the emulator; no real database was opened or migrated).
- [ ] Not verified on an API 24 device (no such emulator exists here).
- [ ] Not committed (the developer asked for no commit, push or merge).

## 2026-11-28 — Technical review and manual-test preparation (branch `feature/expense-management`, uncommitted)
- [x] Developer decisions recorded:
  - D-015 Accepted: epoch-day architecture, legacy `transaction_date` kept, edit date rule, `room-testing` removal.
  - D-016 Accepted: UTC-date policy as the default, with limitations documented.
  - `TRANSACTION_DATES.md` §7 now states what the read-only count can and cannot establish, and adds a post-upgrade consistency query.
- [x] **Technical review** written to `docs/TECHNICAL_REVIEW.md`. **No production code, test code or dependency was changed.**
  - Maximum amount: some cap is required (`Long` totals, SQLite `SUM` overflow), but the exact value is a product choice. Keep it.
  - Lifecycle mismatch: the catalog says 2.6.1, the compile classpath resolves 2.8.7 and the runtime classpath 2.9.4. Activity Compose and Core KTX have the same pattern.
    - Dry run of the alignment (catalog backed up, edited, all 174 configurations resolved, restored and checked byte-identical by SHA-256): **0 runtime classpaths changed**; 7 compile classpaths rose to the runtime versions.
    - Not applied.
  - Process death and stale midnight date: both confirmed by code reading. Recommended designs (`SavedStateHandle` with primitive keys; a `dateChosen` flag plus refresh on resume) are documented, not implemented.
  - Lint: 17 warnings categorised.
    - Cleanup before MVP: 7 unused template colours, 1 redundant label.
    - Dependency notices: the 3 Lifecycle ones are the version mismatch; 2 are deliberately pinned.
    - 1 lint check that can't load. None is a correctness issue.
  - API 24:
    - Static review found no unsupported API (lint `NewApi` clean; manual search).
    - Only an API 37 system image is installed. Google's repository offers free API 24 images (`default;x86_64` ~400 MB, `google_apis;x86_64` ~1.07 GB). Not downloaded.
    - **Runtime compatibility not verified.** The date picker uses a different calendar implementation below API 26.
  - Accessibility and large fonts:
    - Code review, plus screenshots at a 2.0× font scale from a temporary test in the isolated app (deleted afterwards; no device setting changed).
    - **Found:** in list rows the amount wraps inside the number ("₹99,99,99,999." / "99"), and the description shrinks to about 3 words.
    - Add and edit forms: nothing clipped.
    - The delete dialog could not be checked this way: it uses its own window, which ignores the test's font override.
    - TalkBack not run.
- [x] `docs/MANUAL_TESTING.md`: Android Studio steps for the `isolated` variant, plus a checklist for amounts, editing, cancelling, unfinished input, deleting, persistence, themes, rotation, large fonts, TalkBack and dates.
- [x] `installIsolated` confirmed to exist. `TECH_STACK.md` now warns that `installDebug` or running the `debug` variant replaces the regular app and migrates its database.
- [x] Device safety: the regular app was not installed before or after. The temporary capture runs used `leaveApksInstalledAfterRun`. Afterwards only `com.yatha.moneytracker.isolated` and `.isolated.test` were uninstalled (by hand, which Gradle normally does); `pm list packages | grep yatha` was then empty.
- [x] Test status: no code changed since the last full run in this log (BUILD SUCCESSFUL; JVM 145/145; instrumented 53/53; lint 0 errors, 17 warnings), so it was not repeated.
- [ ] Developer manual test pass (`MANUAL_TESTING.md`).
- [ ] Approval needed before any of the recommended fixes, the catalog alignment, or upgrading the regular installation.
- [ ] Not committed (the developer asked for no commit, push or merge).

The app now has its first user-facing feature: add an expense and see it in the list. Update this log only after work is actually completed and verified.

## 2026-11-28 — Dependency alignment, process-death recovery, date refresh, lint cleanup (branch `feature/expense-management`, uncommitted)
- [x] Developer decisions:
  - Keep the maximum amount (D-009).
  - Approve the catalog alignment (D-017), `SavedStateHandle` (D-018) and the default-date refresh (D-019).
  - Budget stays ₹0.
- [x] **Dependency alignment (D-017):** `coreKtx` 1.16.0, `activityCompose` 1.8.2, `lifecycleRuntimeKtx` 2.9.4. `lifecycle-viewmodel-savedstate` is declared explicitly at 2.9.4.
  - All 174 configurations were resolved before and after, and compared module by module.
  - **0 of 7 runtime classpaths changed.**
  - The 7 compile classpaths rose to the runtime versions.
  - No other dependency changed.
- [x] **Process death (D-018):**
  - New `ExpenseSavedState` (plain values only), wired through `createSavedStateHandle()`.
  - The add form, an open edit screen, and the unfinished add input behind it are restored.
  - The delete confirmation is not restored, and nothing is replayed.
  - A restored edit of a deleted expense closes with "not found".
  - An interrupted save is checked with the new read-only `ExpenseDao.existsWithCreatedAt`, so it cannot be saved twice. No schema change.
- [x] **Default date (D-019):** `dateChosen`, `refreshToday()` on resume (`LifecycleEventEffect`) and when the picker opens.
  - The picker limit and validation share `latestAllowedDate`.
  - The picker no longer reads the system clock.
- [x] **Cleanup:** `res/values/colors.xml` (7 unused template colours) deleted; it is tracked in Git, so it can be recovered. The activity's duplicate `android:label` was removed.
- [x] **Tests added:**
  - JVM: `ExpenseViewModelRestoreTest` (22), `ExpenseViewModelTodayTest` (15), `latestAllowedDate` (1).
  - Instrumented: `ProcessDeathRestorationTest` (3, real `MainActivity`), `DefaultDateRefreshScreenTest` (2), the DAO query (1).
  - One existing expectation now includes `dateChosen = true`.
- [x] **Mutation check:** 11 JVM mutations were planted one at a time, and 3 device mutations together in one run (each aimed at a different test). Every mutation made at least one test fail. Files were restored byte-identical, checked by SHA-256.
- [x] **Real process kill** of the isolated app on the API 37 emulator: Home, then `am kill com.yatha.moneytracker.isolated`; the process was confirmed gone, then the app was relaunched.
  - Restored: the add form (amount, Rent chip, description, default date), and the edit screen with an unsaved amount change. Cancel left the row unchanged.
  - Not restored: an open delete dialog. The row was still there.
  - Afterwards only the isolated app was uninstalled; no Money Tracker package remains.
- [x] **Final verification** (after all changes):
  - `gradlew.bat :app:assembleDebug :app:testDebugUnitTest --rerun :app:lintDebug --rerun`: BUILD SUCCESSFUL. **JVM 183/183.** **Lint: 0 errors, 10 warnings**, down from 17: 9 dependency-version notices (one new, for the explicitly declared `lifecycle-viewmodel-savedstate`) and the Lifecycle lint-jar notice. Nothing suppressed.
  - `ANDROID_SERIAL=emulator-5554 gradlew.bat :app:connectedIsolatedAndroidTest`: BUILD SUCCESSFUL. **Instrumented 59/59** on the Pixel_7 API 37 emulator.
  - The emulator had no `com.yatha` package before or after. The regular app was never installed, opened or modified.
- [ ] Not verified on API 24.
- [ ] TalkBack and large-font checks of the changed screens not repeated. Visual layout is unchanged.
- [ ] Developer manual test pass (`MANUAL_TESTING.md` §4 and §12 updated).
- [ ] Not committed (the developer asked for no commit, push or merge).

## 2026-12-18 — Part E2 responsive UI, accessibility and API 24 verification (branch `feature/expense-management`, uncommitted)
- [x] Re-verified the repository before editing: `C:\Users\yatha\AndroidStudioProjects\money-tracker`, remote `https://github.com/yatharthJhero/money-tracker.git`, branch `feature/expense-management`, HEAD `3937935`. The existing E1/expense-management tracked and untracked work was preserved.
- [x] **Responsive transaction rows:** category and date share the overline; the amount uses the full width on one non-wrapping line; descriptions are no longer limited to two lines. Description input now grows to three lines.
- [x] **Accessibility:** labelled category selectable group with radio roles; category/date errors are polite live regions; headings for app/add/transactions/edit/delete; scrollable delete details; explicit 48 dp minimum targets; expense-specific Edit/Delete descriptions preserved.
- [x] Added `AccessibilityAndResponsiveScreenTest` (6 tests): 320 dp layout at 100%, 150% and 200% font scale with the maximum amount and a 200-character description, plus semantics, headings, scrolling and touch targets.
- [x] Installed Google's free `system-images;android-24;default;x86_64` image and created `Money_Tracker_API_24`. Existing API 37 AVDs were preserved. Mandatory financial cost: **₹0**.
- [x] Made the synthetic migration boundary fixture deterministic across Android time-zone databases: fixed `GMT+12:00` replaces future `Pacific/Fiji` rules. Production migration code did not change.
- [x] **Final verification:**
  - `gradlew.bat assembleDebug testDebugUnitTest lintDebug --rerun-tasks`: BUILD SUCCESSFUL. **JVM 183/183 passed.** Lint: **0 errors, 10 warnings** (7 `GradleDependency`, 2 `NewerVersionAvailable`, 1 `ObsoleteLintCustomCheck`); nothing suppressed.
  - Direct isolated runner on `Money_Tracker_API_24` (API 24): **65/65 passed** in 48.492 s.
  - Direct isolated runner on `Medium_Phone_API_37.0` (API 37): **65/65 passed** in 148.57 s.
  - Total executed passing test cases across the final JVM and two device runs: **313**.
- [x] The regular app (`com.yatha.moneytracker`) and its database were never installed, opened, migrated, cleared or uninstalled. Only `com.yatha.moneytracker.isolated` and its test APK were used.
- [ ] Manual acceptance remains: maximum system font/display size in portrait and landscape, physical TalkBack speech/order, themes, force-stop/device-restart persistence and final developer sign-off.
- [ ] No screenshots were captured during automated verification.
- [ ] Not committed, pushed or merged; awaiting developer acceptance and approval.

## 2026-12-18 — Expense-management manual acceptance and finalization
- [x] Developer reported manual acceptance on **`Money_Tracker_API_24`**, Android 7.0 / API 24.
- [x] Reported **Pass**: adding ₹100 and ₹49.50; whole-rupee and decimal formatting; editing; cancelling an edit; cancelling and confirming deletion; persistence after reopening; screen rotation.
- [ ] Not tested: light/dark themes, large-font readability and physical TalkBack accessibility. These remain explicitly unconfirmed and are not recorded as passing.
- [x] No material failure or release-blocking defect was reported in the performed checks.
- [x] Final non-device verification: `gradlew.bat assembleDebug testDebugUnitTest lintDebug --rerun-tasks --console=plain` — **BUILD SUCCESSFUL in 1m 59s**; JVM **183/183 passed**, 0 failed/errors/skipped; lint **0 errors, 10 warnings** (7 `GradleDependency`, 2 `NewerVersionAvailable`, 1 `ObsoleteLintCustomCheck`).
- [x] Repository audit: schema versions 1 and 2 are present; no mutation markers, secret patterns, build outputs or machine-specific files are included; `git diff --check` is clean apart from Git's informational LF→CRLF notices.
- [x] Developer authorized finalization through the phase handoff after providing these results. Commit and push results are reported in the handoff after they complete.

## 2026-12-18 — Monthly spending analytics (branch `feature/spending-analytics`, uncommitted)
- [x] Created `feature/spending-analytics` from finalized expense management (`a83fb92`); no merge to `main`.
- [x] Added reactive month/currency persistence flow:
  - `[start epoch day, next-month epoch day)` prevents overlap at month/year/leap boundaries;
  - explicit `currency_code = INR` keeps currencies separate;
  - Room returns rows instead of `SUM`, avoiding SQLite 64-bit aggregate overflow.
- [x] Added exact domain analytics (`CalendarMonth`, `MonthlySpendingCalculator`, `PercentageFormatter`):
  - `BigInteger` total/category sums and aggregate formatting;
  - total and transaction count, category totals/counts, highest category, daily average and percentages;
  - half-up nearest-paise average and half-up basis-point percentages;
  - current month divides by elapsed days; history divides by the full calendar month;
  - deterministic category ties use enum declaration order.
- [x] Added a separate `SpendingAnalyticsViewModel` with reactive add/edit/delete updates, previous/next month navigation, no future selection and atomic date/month refresh on resume.
- [x] Added `MonthlySpendingSection` between Add expense and Transactions:
  - loaded/error/empty states, INR-only scope and previous/next destination semantics;
  - exact text plus theme-aware category bars; category/amount/percentage/count remain understandable without colour;
  - 48 dp controls, headings, narrow layout and large-font scrolling.
- [x] No database schema, dependency, permission, backend, network or paid-service change.
- [x] Tests added:
  - JVM: month/leap/year bounds, exact totals beyond `Long`, currency/month isolation, rounding, ties, empty state, navigation, rollover and reactive add/edit/delete.
  - SQLite/device: inclusive/exclusive range, currency filtering and reactive invalidation.
  - Compose/device: loaded/empty summaries, exact accessibility descriptions, disabled future navigation, dark theme, 320 dp width and 200% text.
- [x] Final local verification:
  - `assembleDebug testDebugUnitTest lintDebug`: BUILD SUCCESSFUL.
  - JVM: **206/206 passed** across 17 classes; 0 failures/errors/skips.
  - Lint: **0 errors, 10 warnings** (7 dependency-version suggestions, 2 newer-version notices, 1 dependency lint-check compatibility warning); no analytics code warning.
  - Direct isolated instrumentation on `Medium_Phone_API_37.0` (API 37), serial `emulator-5556`: **70/70 passed**. Only `com.yatha.moneytracker.isolated` and its test APK were installed on that serial.
  - The connected API 24 acceptance device (`emulator-5554`) was never targeted by installation or instrumentation, so its regular-app data was not cleared or migrated.
- [ ] Manual analytics acceptance remains pending: light/dark visual review, maximum font size, physical TalkBack, historical/empty month navigation and live edit/delete checks.
- [x] Developer approved commit and push on 2026-12-18 with message `feat: implement reactive monthly spending analytics`; the resulting hash is reported in the development handoff.

## 2026-12-19 — Dashboard, navigation and design system (branch `feature/dashboard-navigation`)
- [x] Finalized Phase 1 first: audited the analytics tree, ran build/JVM/lint checks, committed exact message `feat: implement reactive monthly spending analytics` as **`279322d`**, pushed `feature/spending-analytics`, and created this branch from that commit. `main` was not modified.
- [x] Added the four peer destinations required by D-021:
  - Home is the default; Transactions, Analytics and Settings use one bounded `SavedStateHandle` state rather than a growing back stack;
  - Back closes Add/Edit, then returns a non-Home destination to Home;
  - one Room singleton/repository and the same expense/analytics ViewModels are shared across destinations.
- [x] Added a responsive finance design system (D-022): stable teal/neutral light and dark schemes, type/spacing/shape tokens, reusable cards/state panels/transaction rows and free native Canvas icons. At 150%+ text, the global Add FAB becomes compact with an explicit accessibility label.
- [x] Implemented a real-data Home dashboard: current-month total/count/daily average, top three categories, newest five expenses, View analytics/View all, empty/loading/error states and edit/delete access. The current-month stream reuses `MonthlySpendingCalculator` and is independent of the Analytics screen's selected history month.
- [x] Implemented date-grouped Transactions with native description/category search, exact amount formatting, category icons and the existing edit/delete confirmation flow.
- [x] Moved Add into a dedicated screen while preserving the existing form, validation, maximum amount, exact paise storage, duplicate guard and SavedStateHandle draft. Edit remains a dedicated full-screen state.
- [x] Moved the completed monthly analytics UI into Analytics without changing its Room query or exact arithmetic.
- [x] Added functional Settings: persisted System/Light/Dark appearance using app-private `SharedPreferences`, accurate privacy statements, version and purpose. No DataStore, Navigation Compose, chart/icon library, permission, service, schema or network path was added.
- [x] Tests added/updated for bounded navigation and Back, destination/process restoration, dashboard/Analytics parity, reactive add/edit/delete, ordering/View all, search, draft preservation, explicit light/dark schemes, theme persistence, headings/touch targets and 320 dp/200% text.
- [x] Final verification:
  - Debug build: **BUILD SUCCESSFUL**.
  - JVM: **211/211 passed** across 19 classes; 0 failures/errors/skips.
  - Lint: **0 errors, 10 existing dependency/tooling warnings**; no dashboard code warning.
  - Medium Phone API 37 (`emulator-5554`, Android 17/API 37): **79/79 isolated instrumented tests passed**; 0 failures/errors/skips. An initial run found two test-harness assumptions (keyboard Back and off-screen lazy content); the corrected focused class passed 7/7 before the final full pass.
  - API 24 instrumentation was intentionally not run: `Money_Tracker_API_24` contains regular manual-acceptance data and remains untouched. API 24 dashboard compatibility therefore remains pending; minSdk is still 24 and the sources compile against it.
- [x] Visual verification on the isolated API 37 app captured Home, Transactions, Add, Analytics, Settings, Dark, 200% text and a true empty dashboard under `artifacts/screenshots/dashboard-navigation/`. Confirmed defects fixed during review: duplicate Home empty-state actions, dark system-bar icon contrast and extended-FAB overlap at large text.
- [x] Restored emulator font scale to 1.0 and left a clean, functioning `com.yatha.moneytracker.isolated` installed and launched. The regular `com.yatha.moneytracker` package was never modified, cleared, uninstalled or migrated.
- [ ] Still requires developer/manual verification: physical TalkBack speech/focus order; landscape at large font; API 24 light/dark/large-text dashboard use; historical/empty Analytics navigation; full manual edit/delete pass through both lists.
- [x] Cost introduced: **₹0**. Finalized as **`a3b93bc`** with exact message `feat: implement dashboard navigation and application design system`, pushed to `origin/feature/dashboard-navigation`, then branched `feature/transaction-detection-foundation` from that commit. `main` was not modified.

## 2026-12-19 — Transaction-detection foundation (branch `feature/transaction-detection-foundation`)
- [x] Researched current official Android notification-listener requirements from API 24 onward: manifest/system binding, explicit Settings grant/revoke, callback threading, reconnect/background constraints, restricted settings, Android 15+ OTP redaction and Play user-data/permissions obligations.
- [x] Verified the Google Play package identities for Google Pay India, PhonePe, Paytm and CRED. Notification formats remain unverified, so profiles are explicitly synthetic-only. No bank package or notification format was guessed.
- [x] Added pure Kotlin structured input, conservative allowlist and deterministic parser:
  - exact positive INR paise, whole/decimal/Indian-grouped amounts and existing maximum;
  - outgoing/incoming plus successful/failed/pending/refund/reversal classification;
  - optional merchant/reference only when explicit;
  - explicit ambiguous/unrecognized reasons for multiple values, missing/conflicting state, unsupported sources, malformed values, balances, promotions and authentication secrets.
- [x] Added a privacy-minimized candidate separate from `Expense`: hashed notification identity, structured fingerprint, review/eligibility state and distinct receipt/actual/date semantics. No raw notification text/key is retained and no candidate creates an expense.
- [x] Added side-effect-free duplicate assessment: replay vs update, consistent source-scoped reference as definite, cross-source/reference conflicts/nearby matching details as possible, and amount-only/out-of-window matches as distinct.
- [x] Added **34 fictional JVM tests** for parser/source/dedup behavior. Final complete JVM suite: **245/245 passed** across 22 classes; 0 failures/errors/skips.
- [x] Documented research, synthetic grammar, privacy safeguards, limitations, proposed schema/atomicity and safe next steps in `TRANSACTION_DETECTION.md`, plus D-023/D-024 and architecture/roadmap/stack updates.
- [x] Final build verification: `assembleDebug testDebugUnitTest lintDebug --rerun-tasks` — **BUILD SUCCESSFUL** in 1m 7s; lint **0 errors, 10 existing dependency/tooling warnings**; no detection-code warning.
- [x] No isolated device run was needed for the Android-independent domain change, and no device was connected when checked. The API 24 acceptance installation/data was not installed over, uninstalled, cleared or migrated.
- [x] No dependency, permission, Android service, manifest, network, SMS, Room schema or regular-app/device-data change. Cost introduced: **₹0**.
- [x] Reverified **245/245** JVM tests, finalized as **`a857070`** with exact message `feat: implement privacy-first transaction detection foundation`, pushed `feature/transaction-detection-foundation`, and created `feature/notification-listener-integration` from that commit. `main` was not modified.

## 2026-12-19 — Notification-listener integration (branch `feature/notification-listener-integration`)
- [x] Rechecked current official Android and Google Play sources for listener binding/lifecycle, API 24+ main-thread callbacks, access/revocation status, Settings destinations, disconnect/rebind rules, bound-service background behavior, Android 13 restricted settings, Android 15+ OTP redaction and sensitive financial-data disclosure/consent.
- [x] Added a minimal `NotificationListenerService` protected by `BIND_NOTIFICATION_LISTENER_SERVICE`; no SMS, Accessibility, sensitive-notification, `INTERNET` or notification-posting permission was added.
- [x] Enforced a closed production format gate before extras are read. All current Google Pay/PhonePe/Paytm/CRED identities remain synthetic-only, so the production service currently extracts no payment title/text and detects no real payment.
- [x] Added a bounded Android-to-domain adapter: at most 2,000 characters per eligible text field, a 32-snapshot oldest-drop queue, one `Dispatchers.Default` consumer, 256 hash-only delivery identities, exact replay suppression, changed-content updates and service-owned cancellation.
- [x] Added connection/disconnection/destroy state and conditional rebind: no callbacks are accepted while disconnected; rebind is requested only if access still appears granted; revocation makes no rebind request.
- [x] Added Settings disclosure/status UX matching the design system:
  - explicitly says Android access covers notifications from all apps, not only payments;
  - explains on-device filtering, no server/raw storage/automatic expense and current synthetic-only behavior;
  - requires **Agree and open settings** after a dedicated disclosure; **Not now**, Back and dismissal do not launch Settings;
  - provides Enabled/Not enabled/Couldn't check state, manage/revoke instructions, Android 13 sideload warning, API 30 detail intent plus list fallback and resume refresh.
- [x] Added **17 JVM tests** for production/synthetic isolation, source filtering, structured mapping, missing/malformed data, OTP/credential rejection, replay/update behavior, asynchronous/cancelled work, lifecycle/rebind and denial/grant/revocation/unavailable status. Current complete suite: **262/262 passed**.
- [x] Extended the isolated Compose test source for disclosure/cancel/affirmative launch at 320 dp and 200% text, including scrollable disclosure content and 48 dp actions; `compileIsolatedAndroidTestKotlin` succeeds. No device was connected or modified; execution remains pending.
- [x] Final non-device verification: `assembleDebug testDebugUnitTest lintDebug --rerun-tasks` — **BUILD SUCCESSFUL in 27s**; JVM **262/262 passed** across 26 classes, 0 failures/errors/skips; lint **0 errors, 10 existing dependency/tooling warnings** and no listener-code warning.
- [x] No Room schema/entity, candidate persistence, expense write, network path, analytics, external API, dependency or paid service change. Cost introduced: **₹0**.

## 2026-12-19 — Real-world transaction validation preparation (branch `feature/real-world-transaction-validation`, uncommitted)
- [x] Finalized the listener phase first: reverified **262/262** JVM tests, committed exact message
  `feat: integrate privacy-first notification listener and access controls` as **`d968ccd`**, pushed
  `feature/notification-listener-integration`, and created this branch from that commit. `main` was
  not modified.
- [x] Researched official Google Pay, PhonePe, Paytm, CRED and Indian-bank material. The sources
  describe notifications/channels, receipts, SMS/e-mail alerts and in-app history, but publish no
  stable Android title/body contract. These categories and references are recorded in
  `NOTIFICATION_VALIDATION.md`; every production profile remains synthetic-only.
- [x] Added a debug/isolated-only notification sample lab (D-027): disabled until explicit start,
  exactly one selected allowlisted source, five-minute monotonic expiration, 20-sample bound,
  pre-retention authentication-secret rejection and identifier redaction, memory-only state, manual
  edit/review and user-chosen document export. End/expiration/export/listener stop clears all data.
- [x] Kept release behavior closed. It compiles an inert bridge only; the release manifest and mapped
  DEX contain no lab activity, `validation` package, debug coordinator, session controller, redactor,
  export filename or lab resource. The release listener still rejects every current profile before
  extras are read.
- [x] Added a scalable contract envelope and synthetic Google Pay matrix for success/incoming,
  failed/pending, refund/reversal, promotion, balance, request, authentication, malformed and
  ambiguous content, plus repeated-payment/update/duplicate rules. Verified fixtures are physically
  separate and empty.
- [x] Added/extended privacy tests for activation, one-source restriction, automatic expiration,
  capacity, collapsed/expanded secret rejection, identifier redaction, edit revalidation, explicit
  reviewed export and release no-op isolation. Debug JVM suite: **277/277 passed** across 30 classes;
  release JVM suite: **270/270 passed** across 30 classes; 0 failures/errors/skips.
- [x] Required verification: `assembleDebug testDebugUnitTest lintDebug --rerun-tasks` — **BUILD
  SUCCESSFUL in 56s** on the final rerun. Lint: **0 errors, 10 existing dependency/tooling warnings** (7
  `GradleDependency`, 2 `NewerVersionAvailable`, 1 `ObsoleteLintCustomCheck`).
- [x] Release verification: `assembleRelease testReleaseUnitTest --rerun-tasks` — **BUILD SUCCESSFUL
  in 2m 6s**. Mapped APK manifest/DEX inspection found zero forbidden lab components/classes/strings;
  only the expected inert release bridge is present.
- [x] `compileIsolatedKotlin compileIsolatedAndroidTestKotlin` — **BUILD SUCCESSFUL in 11s**. This was
  compile-only: no emulator/device was installed, opened, granted access or modified.
- [x] Created the detailed device checklist and engineering privacy-policy draft. Neither is a legal,
  Google Play or device-verification claim.
- [x] Room remains schema version 2. No migration, expense/candidate persistence, automatic expense,
  review queue, SMS/Accessibility/`INTERNET`, analytics/cloud/paid dependency or production profile
  activation was added. Cost introduced: **₹0**.
- [ ] Device checks and genuine Google Pay evidence remain pending separate explicit install and
  collection approvals. The existing API 24 acceptance installation/data was not touched.
- [ ] This phase is intentionally uncommitted and unpushed for developer review.

## 2026-12-21 — Listener runtime validation and fictional device harness (branch `feature/real-world-transaction-validation`, uncommitted)
- [x] Preserved the closed production boundary: every real payment profile is still
  `SYNTHETIC_FIXTURES_ONLY`; verified fixtures remain empty; the listener creates no candidate,
  expense or Room row.
- [x] Added a payload-free process-local listener connection monitor and displayed it separately from
  Android's notification-access grant. This accurately exposes **Enabled + Disconnected**, observed
  after force-stop/reopen on API 24, instead of claiming the retained grant is a live binding.
- [x] Added the separate `synthetic-notification-publisher` Android module. It is visibly
  synthetic/fictional, dependency-free, declares no `INTERNET`, excludes all data from backup/device
  transfer, and posts controlled payment, identifier, OTP, capacity, pending and success scenarios.
  Its package is accepted only by an explicitly active debug/isolated lab session; it is not a
  production payment source and is not bundled into Money Tracker.
- [x] Fixed API-sensitive instrumentation assumptions without weakening coverage: API 24 disclosure
  cancellation uses the platform Back path when dialog child semantics are unavailable; off-screen
  navigation uses actual button semantics; async dashboard/edit checks wait for the intended state.
- [x] Clean API 24 validation AVD (`Money_Tracker_Validation_API_24_Stable`, Android 7.0, Pixel
  profile): **80/80 isolated instrumented tests passed**. Disclosure cancel/affirm, grant/connect,
  background/resume, revoke/regrant/reconnect and force-stop/reopen were exercised. An earlier clean
  `medium_phone` API 24 AVD suffered an Android `system_server` crash and is not counted as an app
  result; the stable clean AVD rerun passed.
- [x] Clean API 37 validation AVD (`Money_Tracker_Validation_API_37`, Android 17): **80/80 isolated
  instrumented tests passed**. Component-detail grant, Android 13+ publisher notification permission,
  listener revoke/clear, regrant/reconnect and process restoration passed. No restricted-settings
  block appeared and no safeguard was bypassed.
- [x] Synthetic runtime privacy checks: payment/identifier examples retained only in the selected
  session; OTP rejected before retention; UPI/e-mail, phone and reference values redacted; raw test
  identifiers/OTP absent from logcat; five-minute expiration and 20-sample capacity enforced; manual
  review required; editing invalidated review; cancelled/expired picker wrote nothing; fresh explicit
  export produced only the documented redacted JSON and cleared the session. Home stayed at ₹0.
- [x] API 37 presentation/accessibility: light portrait and dark landscape at 200% system text were
  readable and scrollable; TalkBack focus/labels were inspected through Android's normal
  Accessibility UI and TalkBack was disabled normally afterward. Fictional-only captures are under
  `artifacts/screenshots/notification-runtime/` and are not notification-format evidence.
- [x] Final debug verification:
  - `assembleDebug testDebugUnitTest lintDebug --rerun-tasks`: **BUILD SUCCESSFUL in 2m 17s**;
    app JVM **279/279 passed** across 30 result files; app lint **0 errors, 10 existing
    dependency/tooling warnings**.
  - `:synthetic-notification-publisher:assembleDebug :synthetic-notification-publisher:lintDebug
    --rerun-tasks`: **BUILD SUCCESSFUL in 25s**; publisher lint **0 issues** after explicit
    backup/transfer exclusions.
- [x] Final release verification: `:app:assembleRelease :app:testReleaseUnitTest --rerun-tasks` —
  **BUILD SUCCESSFUL in 2m 5s**; release JVM **271/271 passed**. APK Analyzer with R8 mappings found
  zero release manifest/DEX occurrences of the lab activity, controller/session/redactor, publisher
  package/constant or lab label. The expected inert `ReleaseNoOpNotificationSampleCapture` remains;
  the release APK declares no `INTERNET` permission.
- [x] Updated architecture, decision D-028, listener, detection, privacy, roadmap, stack, validation
  record and row-level checklist. `NOTIFICATION_VALIDATION.md` contains the exact future physical
  Google Pay-only procedure: approved exact serial, isolated package only, normal Settings flow,
  no safeguard bypass, no test purchase/credentials, new notification only, two manual redaction
  reviews, explicit export, revoke and isolated-only cleanup.
- [x] The existing `Money_Tracker_API_24` acceptance installation/data was never launched, installed
  over, migrated, cleared or uninstalled. No physical phone, Google Pay account, real payment or real
  notification was used.
- [ ] Physical/OEM restricted-settings behavior, physical TalkBack speech/focus quality and genuine
  consented Google Pay format evidence for one version/locale remain explicitly pending.
- [ ] No commit or push was performed, as requested.
