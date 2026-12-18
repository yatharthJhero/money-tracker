package com.yatha.moneytracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's single on-device SQLite database.
 *
 * Schema history:
 * - 1: first release of the `expenses` table.
 * - 2: adds `transaction_epoch_day` ([MIGRATION_1_2], docs/DECISIONS.md D-015).
 *
 * Schema changes:
 * - Increase [version], add a migration (an `AutoMigration` or a manual `Migration`) and
 *   register it in [create]. Test it with `MigrationTest`.
 * - The exported schema for every version is written to `app/schemas/` and must be committed.
 * - Destructive migration (wiping user data) is intentionally NOT enabled. A missing migration
 *   makes Room throw at startup instead of deleting the user's financial records.
 */
@Database(
    entities = [ExpenseEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class MoneyTrackerDatabase : RoomDatabase() {

    abstract fun expenseDao(): ExpenseDao

    companion object {
        /** File name of the database inside the app's private storage. */
        const val DATABASE_NAME = "money_tracker.db"

        @Volatile
        private var instance: MoneyTrackerDatabase? = null

        /**
         * Returns the process-wide database instance, creating it on first use.
         * Opening a Room database is expensive, so the app should hold only one.
         */
        fun getInstance(context: Context): MoneyTrackerDatabase =
            instance ?: synchronized(this) {
                instance ?: create(context, DATABASE_NAME).also { instance = it }
            }

        /**
         * Opens (and if needed upgrades) the database file [name]. Every migration is registered
         * here, so tests that open an old database through this function check the same upgrade
         * path the app uses.
         */
        internal fun create(context: Context, name: String): MoneyTrackerDatabase =
            Room.databaseBuilder(context.applicationContext, MoneyTrackerDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
