package com.yatha.moneytracker.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema 1 → 2: adds `transaction_epoch_day`, the calendar date of each expense
 * (docs/DECISIONS.md D-015, docs/TRANSACTION_DATES.md).
 *
 * What it does, all inside the single transaction Room runs migrations in:
 * 1. Adds the column `transaction_epoch_day`.
 * 2. Fills it with the UTC date of the stored `transaction_date` instant
 *    ([LEGACY_EPOCH_DAY_SQL], `floorDiv(transaction_date, 86 400 000)`).
 * 3. Adds an index for sorting by date.
 *
 * Nothing else is changed: every row, `id`, amount, currency, category, description,
 * `transaction_date` and `created_at` value is kept exactly. Because `transaction_date` is
 * kept, the conversion can always be recalculated later.
 *
 * **Assumption.** A version-1 row holds 12:00 on the chosen date in the phone's time zone at the
 * time of saving, and that zone was not stored. The UTC date of that instant is the chosen date
 * whenever the zone's offset was above −12:00 and at most +12:00. That covers India and every
 * zone from UTC−11:59 to UTC+12:00.
 *
 * **Limitation.** An expense entered at an offset above +12:00 (for example New Zealand summer
 * time, Tonga, Samoa or Kiribati) gets the day *before* its original date. Such a row cannot be
 * told apart from one entered at UTC−10:00 to −11:59 (for example Hawaii) on the previous day:
 * both produce exactly the same stored value. No rule based on the stored data can get both
 * right. Rows that might be affected have a UTC time of day from 22:00 to 23:59, or exactly
 * 00:00; that set also contains rows this rule converts correctly.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `expenses` ADD COLUMN `transaction_epoch_day` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `expenses` SET `transaction_epoch_day` = $LEGACY_EPOCH_DAY_SQL")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_expenses_transaction_epoch_day_id` " +
                "ON `expenses` (`transaction_epoch_day`, `id`)",
        )
    }
}

/**
 * `floorDiv(transaction_date, 86 400 000)` in SQLite. SQLite's integer division rounds toward
 * zero, so negative values (dates before 1970) take the second branch. That branch never negates
 * the value, which keeps it free of overflow for every 64-bit integer.
 */
internal const val LEGACY_EPOCH_DAY_SQL =
    "CASE WHEN `transaction_date` >= 0 THEN `transaction_date` / 86400000 " +
        "ELSE (`transaction_date` + 1) / 86400000 - 1 END"
