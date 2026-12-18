# Transaction dates and time zones

**Date:** 2026-11-28
**Status:**
- **Implemented** on `feature/expense-management` (D-015, database schema version 2). Not committed.
- **D-015 and D-016 accepted** by the developer (2026-11-28). The UTC-date rule (§6) is the default migration policy, with its limitations documented. Legacy dates in the uncertain window can be neither individually detected nor recovered.
- The developer's regular installation (`com.yatha.moneytracker`) has **not** been upgraded, opened or touched. All device testing used the isolated test app (D-014).

## 1. How dates work now (D-015)

A transaction has a **calendar date**: no time of day and no time zone. It is stored as an **epoch day** (days since 1970-01-01).

| Step | Behaviour | Code |
|---|---|---|
| Entry | The user picks a calendar date. It is stored in `transaction_epoch_day`. `transaction_date` gets 12:00 UTC on that date. | `ExpenseViewModel.saveExpense`, `ExpenseMapper` |
| Storage | `transaction_epoch_day` is the source of truth. `transaction_date` keeps every version-1 value unchanged and is not used for display or sorting. | `ExpenseEntity` |
| Display | The date's UTC midnight, formatted by a `DateFormat` set to **UTC**, in the device's locale. The device's time zone has no effect. | `CalendarDateFormatter.format` |
| Edit | Pre-filled with the stored date. An unchanged date keeps the stored timestamp exactly; a new date also sets it to 12:00 UTC on that date. | `ExpenseViewModel.startEdit` / `saveEdit`, `Expense.withTransactionDate` |
| Sorting | `ORDER BY transaction_epoch_day DESC, id DESC` (indexed). | `ExpenseDao.observeAll` |
| "Today" | The **only** zone-dependent step: the device's local date, including daylight saving. Used for the add form's default date and the "not in the future" rule. | `CalendarDate.of(now, zone)` |
| Not in the future | Adding: date ≤ today. Editing: date ≤ the later of today and the expense's own date (§9). | `validateExpenseForm` |
| Date picker | Material 3 works in UTC milliseconds: `toUtcMidnightMillis` in, `CalendarDate.ofUtcMillis` out. The selectable-dates rule (`NotAfter`) also reads its values as UTC dates. | `ExpenseForm.kt` |

`CalendarDate` does all conversions with integer arithmetic (Howard Hinnant's civil-date algorithms, proleptic Gregorian, years 1–9999). It needs no `java.time` and no desugaring, so it works on minSdk 24. It rejects dates that do not exist (30 Feb; 29 Feb outside leap years).

## 2. How dates worked in version 1 (D-008, superseded)

| Step | Behaviour |
|---|---|
| Entry | Stored in `transaction_date` as the epoch milliseconds of **12:00 in the device's time zone at the moment of saving**. |
| Storage | The zone used at entry was **not stored**. Only the instant was. |
| Display, edit pre-fill, sorting, future check | All read the instant in the device's **current** zone. A changed date during an edit became noon in the zone at the time of the edit. |

The stored value depended only on the chosen date and the zone; the device clock did not affect it.

## 3. What the investigation tested

- `app/src/test/.../domain/time/TransactionDateTimeZoneTest.kt` (JVM). It runs every region time zone known to the JDK, for every day of 2026.
- An independent cross-check in Python (`zoneinfo`, IANA tzdata 2025.3, 554 region zones, every day of 2026). A further survey found that every zone's UTC offset at local noon since 1900 lies between −12:00 and +14:00.

| Question | Result |
|---|---|
| Within one zone, did noon survive every daylight-saving change? | **Yes.** In 2026 there are 0 zone-days where noon fails to round-trip (JVM and Python). |
| Would midnight have been safe? | **No.** 6 zone-days in 2026 have no 00:00 at all (Africa/Cairo, America/Havana, America/Santiago and its alias Chile/Continental, Asia/Beirut, Atlantic/Azores). |
| Could every date be stored at local noon? | **No**, in rare historical cases. Pacific/Apia skipped 30 Dec 2011 and Pacific/Kwajalein skipped 21 Aug 1993. |
| Did the date survive a change of time zone? | **Only if the move was less than 12 hours.** See the table below. |
| Was sorting by instant the same as sorting by date? | **Not always.** 28 Nov entered at UTC+14 was stored as an *earlier* instant than 27 Nov entered at UTC−11. |

Version 1, expense entered for **28 Nov 2026**, later viewed after the phone changed time zone:

| Entered in | Viewed in | Clock difference | Version 1 showed | Version 2 shows |
|---|---|---|---|---|
| India (+5:30) | London | −5:30 | 28 Nov | 28 Nov |
| India | New York (−5) | −10:30 | 28 Nov | 28 Nov |
| India | Kiritimati (+14) | +8:30 | 28 Nov | 28 Nov |
| India | Los Angeles (−8) | −13:30 | **27 Nov** ✗ | 28 Nov |
| India | Honolulu (−10) | −15:30 | **27 Nov** ✗ | 28 Nov |
| Los Angeles | India | +13:30 | **29 Nov** ✗ | 28 Nov |
| Auckland (summer, +13) | Honolulu | −23:00 | **27 Nov** ✗ | 28 Nov (new entries); see §6 for migrated ones |

Version 2 shows the stored calendar date in every zone. For rows migrated from version 1, that is the date the migration derived (§6).

## 4. Conclusions about D-008

1. Noon was a good *instant* for a date within one zone, because daylight saving never skips or repeats it.
2. It still stored an **instant**, not a **calendar date**. Display, edit pre-fill, sorting and the future-date check all depended on the device's current zone. After moving 12 or more hours away, every past expense appeared a day early or late.
3. Smaller findings, and what happened to them:
   - `ExpenseRow` cached the formatted date per instant, so a zone change while the screen was open was not shown. **Resolved:** the date text no longer depends on the zone.
   - `CalendarDate` accepted day 31 in every month (30 Feb became 2 Mar). **Fixed:** invalid dates are rejected.
   - The date picker computes "today" when it opens, so it is stale if left open across midnight. **Unchanged** (§9).

## 5. Options considered

| Option | Independent of time zone? | Schema change | Assessment |
|---|---|---|---|
| A. Keep noon in the local zone (version 1) | No | None | Wrong date after moves of 12 h or more. |
| B. Same column, but store and always read as UTC noon | Yes | No new column, but the meaning of existing values changes | Still needs a data migration. Any code that formats the value with the default zone silently shows the wrong day again. Error-prone. |
| C. Store the entry zone ID beside the instant | Yes, if the zone is known | New column | Existing rows have no zone. Time-zone rule updates can still move dates. Most complex. |
| D. ISO text `"2026-11-28"` | Yes | New column | Readable and sorts correctly as text. Needs string parsing and validation everywhere. |
| **E. Epoch day `INTEGER`** | **Yes** | New column | Compact and sorts numerically; months are integer ranges, which suits future monthly totals; computable on API 24. **Chosen (D-015).** |

## 6. Migrating version-1 rows: what can and cannot be recovered

**Assumption.** Every version-1 row was written by manual entry. Its value is 12:00 on the chosen date `D`, in whatever zone the phone used at the time (or at the time of the last edit that changed the date). Call that zone's offset `o`. The zone was not stored. Offsets at local noon lie between −12:00 and +14:00.

The stored value is therefore `t = (UTC midnight of D) + 12:00 − o`. Its UTC time of day is `12:00 − o`.

**The migration's rule:** date = the UTC date of `t` = `floorDiv(t, 86 400 000)`.

| Offset at entry | UTC time of day of `t` | Rule gives | Result |
|---|---|---|---|
| above −12:00, up to +12:00 (India, all of the Americas, Europe, Africa, Asia, Australia, Fiji…) | 00:00 to 21:59, or 22:00 to 23:59 for −10:00 to −11:59 | `D` | **Exact** |
| above +12:00, up to +14:00 (NZ summer +13, Chatham +12:45/+13:45, Tonga, Samoa, Tokelau, Kiribati Line/Phoenix Islands) | 22:00 to 23:59 of the previous UTC day | `D − 1` | **One day early** |
| exactly −12:00 (uninhabited; historically Kwajalein until 1993, Kanton until 1979) | 00:00 of the next UTC day | `D + 1` | **One day late** |

**Correction: uncertain rows cannot be individually identified.** An earlier version of this document said that rows which could be misread are "detectable". That was overstated. What is true:

- Any row the rule might get wrong has a UTC time of day from **22:00 to 23:59, or exactly 00:00**. Call this the *uncertain window*. A row outside the window is converted exactly, because its value can only have come from one date.
- The window also contains rows the rule converts **correctly**: Hawaii (−10), French Polynesia, the Cook Islands, American Samoa and Niue (−11), and Fiji (+12).
- Different dates entered in different zones produce **identical** stored values:

  | Stored value (UTC) | Could be | Or |
  |---|---|---|
  | 27 Nov 23:00 | 28 Nov in Auckland (+13) | 27 Nov in Pago Pago (−11) |
  | 27 Nov 22:00 | 28 Nov in Kiritimati (+14) | 27 Nov in Honolulu (−10) |
  | 27 Nov 23:00 | 28 Nov in Tongatapu (+13) | 27 Nov in Niue (−11) |
  | 28 Nov 00:00 | 28 Nov in Fiji (+12) | 27 Nov at Etc/GMT+12 (−12) |

  So a row in the window has exactly two possible dates on consecutive days, and nothing in the row says which is right.
- `created_at` cannot settle it, because version 1 let an edit move the date without changing `created_at`.

**Conclusion:**
- The original date is recovered exactly for every entry made above −12:00 and up to +12:00, including every entry made in India (12:00 IST = 06:30 UTC, never in the window).
- It **cannot be determined** for rows in the window when the entry zone is unknown.
- The rule picks the earlier date for those rows. That is right for −10:00 to −11:59 entries and one day early for entries above +12:00. D-016 accepted this as the default policy.
- **Side benefit:** for rows outside the window, the rule also corrects rows that version 1 *displayed* on the wrong day because the phone had moved.

## 7. The migration as implemented

`MIGRATION_1_2` in `data/local/Migrations.kt`. Room runs it inside one transaction: either every row is converted or none is. There is no destructive fallback, so a failed or missing migration stops the app from opening the database instead of deleting it.

```sql
ALTER TABLE `expenses` ADD COLUMN `transaction_epoch_day` INTEGER NOT NULL DEFAULT 0;
UPDATE `expenses` SET `transaction_epoch_day` =
    CASE WHEN `transaction_date` >= 0 THEN `transaction_date` / 86400000
         ELSE (`transaction_date` + 1) / 86400000 - 1 END;   -- floor division, also before 1970
CREATE INDEX IF NOT EXISTS `index_expenses_transaction_epoch_day_id`
    ON `expenses` (`transaction_epoch_day`, `id`);
```

- **Nothing is deleted or rewritten.** `id`, `amount_minor`, `currency_code`, `category`, `description`, `transaction_date` and `created_at` keep their exact values. AUTOINCREMENT's counter is unchanged, so deleted ids are still never reused. Because `transaction_date` is kept, the conversion can be recalculated if D-016 chooses a different policy.
- The negative branch never negates the value, so it cannot overflow for any 64-bit integer (an earlier draft used `-(-t + 86399999)`, which overflows for the smallest values).
- The entity declares the same default and index. Room compares the migrated schema with the entities when it opens the file and refuses to continue if they differ.

### Read-only count before upgrading a device with real data (not run)

This counts the rows in the uncertain window. **It has not been run on any real installation.** It is for the developer to run, or for Claude only with explicit approval.

```sql
SELECT COUNT(*) FROM expenses
WHERE ((transaction_date % 86400000) + 86400000) % 86400000 >= 79200000
   OR ((transaction_date % 86400000) + 86400000) % 86400000 = 0;
```

- **How:** start the *installed* regular app from its launcher icon. Then open Android Studio → App Inspection → Database Inspector and run the query in a new query tab. A `SELECT` changes nothing.
  - Do **not** press Run with the `debug` variant first: that installs this branch, which migrates the database.

**What the count can establish:**
- **0:** no stored value is in the uncertain window. Under the migration assumption (§6), every row will get exactly its original date.
- **N > 0:** at most N rows might get the wrong date, each by exactly one day. Replace `COUNT(*)` with `id, amount_minor, description, transaction_date` to list them, so they can be checked against memory or receipts.

**What it cannot establish:**
- **Which** of the N rows are actually wrong. A row entered in Auckland and one entered in Hawaii a day earlier are identical, so N is an upper bound, not a count of errors.
- **Whether the assumption holds.** A row written any other way is not covered: edited with a database tool, written by a different build, or saved with an unusual clock or zone setting. Version-1 rows for dates a zone skipped (Apia 30 Dec 2011) lie outside the window and still convert to the neighbouring day.
- Whether the date the user originally picked was the intended one.
- Anything about rows added or edited after it was run. Run it immediately before upgrading.
- Whether the migration itself ran correctly. After upgrading, check that instead with:
  ```sql
  SELECT COUNT(*) FROM expenses WHERE transaction_epoch_day !=
      CASE WHEN transaction_date >= 0 THEN transaction_date / 86400000
           ELSE (transaction_date + 1) / 86400000 - 1 END;
  ```
  It should return 0. The migration sets every legacy row this way, and every version-2 write keeps the relationship: a new or changed date stores 12:00 UTC on that date, and an unchanged date keeps both values. This was confirmed on the isolated app's upgraded copy, not on a real installation.

After upgrading, the window query still finds the same legacy rows (until their date is edited), because `transaction_date` is kept.
- To keep a copy of the database before upgrading, export the database from Database Inspector, or use `adb exec-out run-as com.yatha.moneytracker cat databases/money_tracker.db > copy.db` (and the same for `-wal` and `-shm`). This needs a debuggable build. These commands are **unverified** here and were not run against the regular app.

## 8. Verification

See `docs/PROGRESS_LOG.md` (2026-11-28, "Transaction dates: epoch day and schema version 2") for the exact commands and results. In summary:

- **JVM tests:**
  - `CalendarDate` is checked against `java.time` for every date from year 1 to 9999, and against the JDK calendar in every zone every 61 minutes through 2026.
  - The tests also cover month ends, year ends, leap years, daylight-saving days, the formatter in every default zone, and the date picker's selectable dates.
  - Adding, editing and ordering are tested through the ViewModel in several zones.
  - The legacy conversion is tested for exactness, its collisions, and the one-day-early/late cases.
- **Instrumented tests (isolated app only):**
  - `MigrationTest` builds a version-1 file from `app/schemas/.../1.json` with synthetic rows: India, UTC, Los Angeles, New York, São Paulo, Honolulu, Pago Pago, Fiji, Auckland, Chatham, Tongatapu, Kiritimati and Etc/GMT+12, plus dates before 1970, month and year ends, a leap day, the maximum amount, and a deleted id.
  - It migrates the file through the app's own `MoneyTrackerDatabase.create`, and checks:
    - every value and the row count;
    - each derived date;
    - the SQL against floor division for extreme values;
    - the migrated schema against a fresh install;
    - that Room refuses to open the file without the migration and leaves it intact.
  - `TransactionDateScreenTest` checks the list and the real date picker after the default time zone changes.
- **On-device upgrade (isolated app):**
  1. A version-1 build was installed and three expenses were entered through its UI.
  2. The version-2 build was installed over it with `adb install -r`.
  3. Every version-1 value was byte-for-byte identical in a database copy afterwards, the derived epoch day equalled `floorDiv(transaction_date)` for every row, and the on-screen labels were identical.
- **Mutation checks:** deliberately planted bugs (formatter in the device zone, picker rule in the local zone, raw offset instead of daylight saving, a missing century leap-year rule, the edit date rule, the timestamp not following a new date, truncating instead of flooring in SQL, sorting by `transaction_date`, a missing index) were each caught by at least one test. The source was restored byte-for-byte afterwards.
- **Why not `MigrationTestHelper`:** `room-testing` was approved, but its helper crashes here (`AbstractMethodError`). It needs `kotlinx-serialization` 1.8, while the app ships 1.7.3, and instrumented tests must use the app's versions. Upgrading would be an unrelated dependency upgrade, so it was removed again (D-015).

## 9. Remaining limitations

- **Legacy rows entered above UTC+12** come out one day early, and rows entered at exactly UTC−12 one day late. They cannot be identified individually (§6). Accepted as a limitation (D-016).
- **Legacy rows for dates a zone skipped** (Apia 30 Dec 2011, Kwajalein 21 Aug 1993) were stored by version 1 as an instant on a neighbouring day. The migration converts what was stored, not what was intended. New entries are unaffected.
- **Editing after moving west:** an expense dated "today" in India is, in Los Angeles, dated after the local today. The edit form therefore allows dates up to the later of today and the expense's own date. A *newly chosen* date still cannot be in the future.
- **"Today" goes stale across midnight:** the add form's default date is set when the form is created or reset after a save. The date picker's upper limit is set when it opens. Neither updates if the app is left open past midnight. Saving still validates against the current date, so a future date can never be saved.
- **`transaction_date` for new entries** is 12:00 UTC, not a real time. Code must use `transactionDate` (the epoch day) for anything date-related. Formatting `transaction_date` in the device zone would show the next day at UTC+12:00 and beyond (Fiji, New Zealand, Tonga, Kiribati).
- **Supported years:** 1–9999. A stored epoch day outside that range makes loading fail loudly instead of showing a wrong date.
