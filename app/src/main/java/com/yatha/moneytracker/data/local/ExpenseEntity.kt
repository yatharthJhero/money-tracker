package com.yatha.moneytracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room representation of a row in the `expenses` table.
 *
 * This class belongs to the data layer only. The rest of the app works with
 * [com.yatha.moneytracker.domain.model.Expense]; convert with the functions in
 * `ExpenseMapper.kt`.
 *
 * Column names are explicit so that renaming a Kotlin property never silently
 * changes the database schema.
 *
 * @property id Database-generated primary key. `0` means "not inserted yet";
 *   Room then lets SQLite assign the next id.
 * @property amountMinor Amount in minor currency units (paise for INR). Never a floating-point value.
 * @property currencyCode ISO 4217 currency code, stored explicitly for every row.
 * @property category Name of the [com.yatha.moneytracker.domain.model.ExpenseCategory]
 *   constant (for example `"FOOD"`), never its ordinal.
 * @property description Optional free-text note; empty string when absent.
 * @property transactionTimestamp Column `transaction_date`: an instant on the transaction's date,
 *   in epoch milliseconds. Kept unchanged from schema version 1, where it was the only date
 *   column and held 12:00 in the phone's time zone at the time of saving. New manual entries
 *   store 12:00 UTC on [transactionEpochDay]. Not used for display or sorting.
 * @property transactionEpochDay Column `transaction_epoch_day` (schema version 2): the calendar
 *   date of the transaction as days since 1970-01-01. The source of truth for the date shown,
 *   edited and sorted by (docs/DECISIONS.md D-015). `defaultValue` matches the `DEFAULT 0` that
 *   [MIGRATION_1_2] needs for `ALTER TABLE`; Room always writes the real value.
 * @property createdAt When the expense was recorded in the app, in epoch milliseconds.
 */
@Entity(
    tableName = "expenses",
    indices = [Index(value = ["transaction_epoch_day", "id"], name = "index_expenses_transaction_epoch_day_id")],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "amount_minor")
    val amountMinor: Long,

    @ColumnInfo(name = "currency_code")
    val currencyCode: String,

    @ColumnInfo(name = "category")
    val category: String,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "transaction_date")
    val transactionTimestamp: Long,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    // Last, so a fresh install has the same column order as a database migrated from version 1.
    @ColumnInfo(name = "transaction_epoch_day", defaultValue = "0")
    val transactionEpochDay: Long,
)
