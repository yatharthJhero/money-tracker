# Technical review before MVP (2026-11-28)

Scope: the review items the developer asked for on `feature/expense-management`. **No production code or dependency was changed by this review.** Evidence and commands are in `docs/PROGRESS_LOG.md` (same date, "Technical review").

| # | Topic | Verdict | Fix before MVP? |
|---|---|---|---|
| 1 | Maximum amount ₹99,99,99,999.99 | Some cap is technically needed; this exact value is a product choice | No; keep it |
| 2 | Lifecycle 2.6.1 declared vs 2.9.4 resolved | Misleading catalog; the app actually compiles against 2.8.7 and runs on 2.9.4 | Yes (version alignment only, no runtime change) |
| 3 | Form state lost after process death | Confirmed by code; `SavedStateHandle` is already on the classpath | Yes |
| 4 | Default date stale after midnight | Confirmed by code | Yes (small) |
| 5 | 17 lint warnings | None is a bug; 8 are cleanup, 9 are dependency notices | Cleanup only |
| 6 | API 24 compatibility | No unsupported API found statically; **not verified at runtime** | Run on an API 24 emulator |
| 7 | Accessibility and large fonts | One visible problem in list rows at 200 % font; several screen-reader gaps | Rows, error announcements |

**Follow-up (2026-11-28, after the developer's decisions):**
- §1: the cap is kept.
- §2: alignment applied (D-017). 0 of 7 runtime classpaths changed.
- §3: implemented (D-018). It also prevents a duplicate when the process dies during a save, the "residual edge" below.
- §4: implemented (D-019). Today is also re-read when the date picker opens.
- §5: the 7 template colours and the redundant label were removed. Lint is now 0 errors and 10 warnings: 9 dependency-version notices (one new, for the explicitly declared `lifecycle-viewmodel-savedstate`) and the lint-jar notice. No warning was suppressed.
- §6: runtime verification is complete on API 24 and API 37.
- §7: the responsive/accessibility fixes and automated coverage are complete; physical TalkBack, maximum-font landscape and theme checks remain manual.

## 1. Maximum expense amount (₹99,99,99,999.99 = 99 999 999 999 paise)

**Why it exists (D-009):**
- It keeps totals safe in a `Long`. `Long.MAX_VALUE` is 9 223 372 036 854 775 807 paise, so about 92 million maximum-size expenses fit in one sum.
  - Without any cap, one huge amount plus any other would overflow.
  - In Kotlin, a `Long` overflow silently wraps to a wrong total. In SQLite, `SUM()` raises an "integer overflow" error.
- It also rejects obviously mistyped input.

**Is it technically necessary?**
- *Some* upper bound is necessary for the reason above.
- *This particular value* is not technical. Storage (`INTEGER`, 64-bit), parsing (`BigDecimal`) and formatting all handle far larger values.

| Constraint | Limit in paise | Status at the cap |
|---|---|---|
| `Long` sum of N expenses | N × cap < 9.2 × 10¹⁸ | Safe up to ~92 million rows |
| Exact `Double` (only if a future chart or export converts) | 2⁵³ ≈ 9 × 10¹⁵ | Safe |
| `Float` (Compose drawing, if charts ever use amounts) | exact only to 16 777 216 (₹1.67 lakh) | Charts would be approximate; never feed them back into money |
| Spreadsheet export (15 significant digits) | 10¹⁵ | Safe |

**Trade-offs:**
- A lower cap, such as ₹1 crore, would catch more typos with extra zeros, but it would block real large expenses like a home purchase.
- A higher cap reduces the overflow margin, and long amounts already wrap badly at large font sizes (§7).

**Recommendation:** keep the cap for the MVP.
- If typos with extra zeros turn out to matter in user testing, add a "this is unusually large, continue?" confirmation instead of lowering the hard cap.
- Note that `Expense` enforces only `amount > 0`, not the cap. A future importer must apply the same cap, or imported rows above it could not be edited without changing the amount.

## 2. Lifecycle catalog mismatch

*Applied 2026-11-28; see D-017 for the before/after resolution.*

**Facts** (from `gradlew :app:dependencies` and `dependencyInsight`):

| Library | Catalog declares | Compile classpath | Runtime classpath (shipped) |
|---|---|---|---|
| `lifecycle-runtime-ktx`, `lifecycle-viewmodel-ktx`, `lifecycle-runtime-compose` | 2.6.1 | **2.8.7** | **2.9.4** |
| `activity-compose` | 1.8.0 | 1.8.0 | 1.8.2 |
| `core-ktx` | 1.10.1 | 1.10.1 | 1.16.0 |

**Cause:**
- Gradle picks the highest requested version ("conflict resolution between 2.9.4, 2.8.7, 2.6.1 and 2.9.2").
- AndroidX Lifecycle modules form an *atomic group*, so they all move together.
- The higher versions come from the Compose BOM 2026.02.01 libraries. For example, `compose.runtime:runtime-saveable` 1.10.4 depends on `lifecycle-runtime-compose` 2.9.4.
- Some of those dependencies are visible only at runtime, so the compile and runtime classpaths resolve differently.
- The declared 2.6.1 is therefore used nowhere.

**Risk:**
- No crash risk today, because AndroidX minor versions are backward compatible.
- The catalog misleads readers, though: the app compiles against 2.8.7 but ships 2.9.4.
- Code may unknowingly depend on what the Compose BOM happens to bring in. Fixes 3 and 4 below would use Lifecycle 2.7+/2.8+ APIs.

**Safe correction** (not applied; it changes `gradle/libs.versions.toml`, so it needs approval):
```toml
lifecycleRuntimeKtx = "2.9.4"   # optionally rename the key to "lifecycle"
activityCompose = "1.8.2"
coreKtx = "1.16.0"
```

Dry run on 2026-11-28 (catalog backed up, edited, all 174 configurations resolved, then restored and checked byte-identical by SHA-256):
- **Every runtime classpath was unchanged**: the APK and test APKs get the same versions.
- Only the 7 compile classpaths (plus the declared `implementation` set) moved up to the runtime versions.

This is an alignment, not an upgrade. After applying it, run the full build, tests and lint. Do **not** take lint's suggestions to jump to 2.11.1, 1.13.0 or 1.19.1 as part of this change.

## 3. Form state after process death

*Implemented 2026-11-28; the final design and its remaining limitations are in D-018. The "residual edge" below is now handled.*

**Current behaviour (from the code):**
- The add form, the edit form and the pending delete live only in `MutableStateFlow`s inside `ExpenseViewModel`.
- They survive rotation, because the ViewModel survives.
- They do **not** survive process death. Android kills a backgrounded app, the user returns from Recents, and they find an empty add form, no edit screen and no dialog.
- Already saved across process death: the date picker's open/closed flag and its selection (`rememberSaveable`), and the list's scroll position.

**Recommendation: `SavedStateHandle`** (no new library):
- `lifecycle-viewmodel-savedstate` is already on both classpaths (2.8.7 compile / 2.9.4 runtime). Declare it explicitly at the aligned version, as D-010 did for the other Lifecycle artifacts.
- **Wiring:**
  - Change the factory to `initializer { ExpenseViewModel(repository, createSavedStateHandle()) }`.
  - Keep the `MutableStateFlow`s as they are. After each change, also write the fields to the handle; in `init`, rebuild state from the handle.
- **Store only primitives,** so JVM tests can use `SavedStateHandle()` directly. A `Bundle` would fail in local unit tests.
  - Add form: `amountText` (String), `category` (enum name or null), `description` (String), `date` (epoch day, Long), and `dateChosen` (see §4).
  - Edit form: the same fields, plus the original expense's id, amount, currency, category, description, epoch day, timestamp and `createdAt`. That lets the edit screen come back without a database read, and `saveEdit` still reports "not found" if the row disappeared.
  - Do not store `errors`, `isSaving` or messages. Restore with `isSaving = false`; errors reappear on the next Save.
- **Pending delete:** do not restore it. A destructive confirmation should not reappear unexpectedly; the user simply taps Delete again.
- **Size and privacy:** under 1 KB, well inside the Bundle limit. Saved state stays on the device, in memory owned by the system for the task. It is not part of Auto Backup.
- **Residual edge:** if the process dies *during* a save that had already committed, the restored form still holds the values, and a second Save would add a duplicate. This is rare; accept it for the MVP.
- **Tests:**
  - JVM: create a ViewModel, type, then create a second ViewModel with the same handle and assert that the fields are restored.
  - Manual: see `docs/MANUAL_TESTING.md` (Home, then `am kill`, then reopen from Recents).
- **Rejected alternatives:**
  - Moving state into composables with `rememberSaveable`: a larger architecture change.
  - Persisting drafts to Room or DataStore: heavier, and it writes unfinished financial input to disk.

## 4. Default date stale after midnight

*Implemented 2026-11-28 (D-019).*

**Current behaviour:**
- The add form's date is set to today when the ViewModel is created and after each successful save.
- If the app stays open, or in the background, past midnight, the form still shows yesterday.
- The date picker also computes its own "today" with the real clock when it opens, separately from the ViewModel's injected clock.
- Saving still validates against the current date, so a *future* date can never be saved; the problem is only a stale *default*.

**Recommendation:**
1. Add `dateChosen: Boolean = false` to `ExpenseFormState`. `onDateSelect` sets it to true, even if the user picks today's date deliberately. A reset after saving clears it.
2. Add `ExpenseViewModel.refreshToday()`.
   - It recomputes today with the injected clock and zone, and exposes it as a `today` state.
   - It replaces the add form's date **only if** `dateChosen` is false and no save is running.
   - It never changes the edit form, whose date belongs to the expense.
3. Call it from `ExpenseRoute` on every resume, with `LifecycleResumeEffect` (Lifecycle 2.7+, hence §2 first). Returning to the app the next morning, or after a time-zone change, then shows the right default.
4. Have the date picker use the ViewModel's `today` (for `NotAfter`) instead of `System.currentTimeMillis()`. This removes the second clock and makes it testable.
5. After process death (§3), restore a saved date only if `dateChosen` was true; otherwise use the new today.

**Why not a timer at midnight:** someone typing a late-night expense at 23:58 would see the date jump to tomorrow while they type. A refresh on resume never changes the date while the user is looking at it.

**Tests:** JVM tests with the injected clock: refresh after midnight with `dateChosen` false, with it true, while saving, and on the edit form.

## 5. Lint warnings (10; 0 errors)

Verified again on 2026-12-18. The unused template colours and redundant activity label were removed; no warning was suppressed.

| Count | Check | Relevance |
|---|---|---|
| 7 | `GradleDependency` | Informational newer-version notices. Dependency upgrades are separate work. |
| 2 | `NewerVersionAvailable` | The Kotlin Compose plugin must match Kotlin 2.2.10; `kotlinx-coroutines-test` remains aligned with the runtime coroutines version. |
| 1 | `ObsoleteLintCustomCheck` | Lifecycle 2.9.4's bundled lint checks cannot load in this lint version. A future normal Lifecycle/AGP upgrade should resolve it. |

None is a correctness, security or privacy issue.

## 6. API 24 (Android 7.0) compatibility

**Static review:**
- Lint's `NewApi` check (error severity) reported nothing.
- A manual search of `app/src/main` found:
  - `java.time` only mentioned in a comment;
  - `Math.floorDiv(long, long)`, which is API 24;
  - one `Regex` without named groups (named groups need API 26);
  - dynamic colour guarded by `SDK_INT >= S`.
- Resources:
  - Theme parent `Theme.Material.Light.NoActionBar` is API 21.
  - Adaptive icons are in `mipmap-anydpi-v26`, with PNG fallbacks for older versions.
  - `data_extraction_rules.xml` is API 31+, with `backup_rules.xml` covering API 23–30. Both exclude the database (D-007).
- Every library's minSdk is ≤ 24; the manifest merger would fail the build otherwise.
- Room's migration SQL (`ALTER TABLE … ADD COLUMN … NOT NULL DEFAULT`, `CASE`, `CREATE INDEX IF NOT EXISTS`) is supported by the SQLite in Android 7.0 (3.9).

**Runtime verification (2026-12-18):**
- Installed the free `system-images;android-24;default;x86_64` image and created the separate `Money_Tracker_API_24` AVD. The existing API 37 AVDs were preserved.
- The complete isolated suite passed on both API 24 and API 37: **65/65 on each**.
- This covers launch of the real activity, manual expense entry, the pre-API-26 date-picker path, editing, deletion, Room persistence/repository behaviour, version 1 → 2 migration, process-death activity recreation, money formatting, time-zone handling and the Part E2 UI semantics/layout tests.
- The first API 24 run exposed a test-fixture issue: its old time-zone database still predicts Fiji daylight time in November 2026. The migration was correct; the intended +12 boundary fixture now uses the fixed `GMT+12:00` zone and passes on both platforms.
- Manual dark-theme, physical TalkBack and force-stop/device-restart persistence acceptance remain for the developer checklist. The known cosmetic dark-mode launch flash is unchanged.

## 7. Accessibility and large fonts (add, edit, delete)

**Implemented (2026-12-18):**
- A transaction row now places `Category · Date` above the amount. The amount gets the full width with `maxLines = 1` and `softWrap = false`; a long description uses the row width below it instead of being truncated to two lines.
- The description input grows to three lines.
- Category chips are one labelled selectable group with radio-button roles and selected state.
- Category and date errors expose `Error` plus `LiveRegionMode.Polite` semantics.
- App/add/transactions/edit/delete titles are accessibility headings.
- Delete details scroll independently; the warning remains reachable. Chips and app action buttons have explicit 48 dp minimum targets.
- Existing expense-specific Edit/Delete descriptions remain unchanged.

**Automated evidence:**
- `AccessibilityAndResponsiveScreenTest` renders a 320 dp-wide screen at 100%, 150% and 200% font scale with the maximum `₹99,99,99,999.99` amount and a 200-character description, asserting that the amount remains one line and the description remains present.
- It verifies headings, radio-group semantics, polite errors, scrollable delete content and 48 dp actions on add, edit and delete UI.
- All six tests pass on both API 24 and API 37 as part of the 65-test isolated suite.

**Still manual/unverified:**
- Physical TalkBack speech order and announcements.
- Delete-dialog readability in a manually rotated landscape window at maximum system font/display size.
- Measured colour contrast; the app continues to use Material 3 default/dynamic palettes.
- The date button still says `Date: …, button`; an explicit "change date" accessibility action label remains optional follow-up work.
