package com.yatha.moneytracker.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yatha.moneytracker.data.repository.ExpenseRepository
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Database upgrade from schema version 1 to 2 ([MIGRATION_1_2], docs/DECISIONS.md D-015).
 *
 * Every test builds its own version-1 database file, [TEST_DATABASE], inside the isolated test
 * app (D-014) from the committed version-1 schema (`app/schemas/.../1.json`), and deletes it
 * afterwards. The app's real database file is never opened.
 *
 * The upgrade is then run by [MoneyTrackerDatabase.create], the function the app itself uses.
 * After migrating, Room compares the resulting tables and indices with the version-2 entities
 * and throws if they differ, so every test that opens a migrated file also checks its schema.
 * (Room's `MigrationTestHelper` cannot be used here: see docs/DECISIONS.md D-015.)
 *
 * The legacy rows are synthetic: each is what version 1 stored for a manual entry of a given
 * date in a given time zone (12:00 local time on that date).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Before
    fun onlyEverRunInTheIsolatedTestApp() {
        assertEquals("com.yatha.moneytracker.isolated", context.packageName)
        deleteTestDatabases()
    }

    @After
    fun deleteTestDatabases() {
        context.deleteDatabase(TEST_DATABASE)
        context.deleteDatabase(FRESH_DATABASE)
    }

    /** One row as version 1 stored it, and the date the migration is expected to give it. */
    private data class LegacyRow(
        val id: Long,
        val enteredIn: String,
        val chosenDate: CalendarDate,
        val amountMinor: Long,
        val currencyCode: String,
        val category: String,
        val description: String,
        val createdAt: Long,
        /** Equal to [chosenDate] unless the conversion cannot recover it (see the KDoc of MIGRATION_1_2). */
        val expectedDate: CalendarDate = chosenDate,
    ) {
        val transactionDate: Long = legacyNoon(chosenDate, enteredIn)
    }

    private fun d(year: Int, month: Int, day: Int) = CalendarDate(year, month, day)

    private val legacyRows: List<LegacyRow> = run {
        var nextId = 3L
        fun row(
            zone: String,
            date: CalendarDate,
            expected: CalendarDate = date,
            amount: Long = 12_550L,
            category: String = "FOOD",
            description: String = "Entered in $zone",
        ) = LegacyRow(
            id = nextId.also { nextId += 4 }, // gaps, as after deletions
            enteredIn = zone,
            chosenDate = date,
            amountMinor = amount,
            currencyCode = "INR",
            category = category,
            description = description,
            createdAt = legacyNoon(date, zone) + 3_600_000L,
            expectedDate = expected,
        )
        listOf(
            // India (UTC+5:30): always exact.
            row("Asia/Kolkata", d(2026, 11, 28), amount = 1L, description = "Chai ₹ \"quoted\" 'single' — ✓"),
            row("Asia/Kolkata", d(2025, 12, 31), category = "RENT", amount = 99_999_999_999L),
            row("Asia/Kolkata", d(2026, 1, 1), description = ""),
            row("Asia/Kolkata", d(2024, 2, 29), category = "HEALTH"),
            row("Asia/Kolkata", d(1960, 1, 1)), // before 1970: negative timestamp
            // UTC.
            row("UTC", d(2026, 11, 28)),
            row("UTC", d(2026, 1, 31)),
            // Negative offsets, including daylight saving and the uncertain window (-10, -11).
            row("America/Los_Angeles", d(2026, 11, 28)),
            row("America/Los_Angeles", d(2026, 7, 4)), // summer time, UTC-7
            row("America/Los_Angeles", d(1969, 12, 31)), // just before 1970
            row("America/New_York", d(2026, 3, 8)), // clocks go forward
            row("America/New_York", d(2026, 11, 1)), // clocks go back
            row("America/Sao_Paulo", d(2026, 6, 30)),
            row("Pacific/Honolulu", d(2026, 11, 27)), // UTC-10, 22:00 UTC: in the window, exact
            row("Pacific/Pago_Pago", d(2026, 11, 27)), // UTC-11, 23:00 UTC: in the window, exact
            // Fixed +12:00: 00:00 UTC, exact. Do not use a named zone here: API 24's old
            // time-zone database still predicts Fiji daylight time (+13) in November 2026,
            // while current Android versions know that Fiji no longer observes it.
            row("GMT+12:00", d(2026, 11, 28)),
            // Above +12:00: cannot be recovered; converted to the day before.
            row("Pacific/Auckland", d(2026, 11, 28), expected = d(2026, 11, 27)), // NZ summer time, +13
            row("Pacific/Chatham", d(2026, 11, 28), expected = d(2026, 11, 27)), // +13:45
            row("Pacific/Tongatapu", d(2026, 11, 28), expected = d(2026, 11, 27)), // +13
            row("Pacific/Kiritimati", d(2026, 11, 28), expected = d(2026, 11, 27)), // +14
            row("Pacific/Kiritimati", d(2027, 1, 1), expected = d(2026, 12, 31)), // year end moves too
            // -12:00 (no inhabited zone): 00:00 UTC on the next day, converted one day late.
            row("Etc/GMT+12", d(2026, 11, 27), expected = d(2026, 11, 28)),
        )
    }

    private fun insertVersion1Row(db: SQLiteDatabase, row: LegacyRow) {
        db.execSQL(
            "INSERT INTO expenses (id, amount_minor, currency_code, category, description, transaction_date, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(row.id, row.amountMinor, row.currencyCode, row.category, row.description, row.transactionDate, row.createdAt),
        )
    }

    /**
     * Creates [TEST_DATABASE] exactly as version 1 of the app did: the table and Room's setup
     * queries from the exported version-1 schema, and SQLite's user_version set to 1.
     */
    private fun createVersion1Database(fill: (SQLiteDatabase) -> Unit) {
        val schema = instrumentation.context.assets.open(VERSION_1_SCHEMA).bufferedReader()
            .use { JSONObject(it.readText()) }
            .getJSONObject("database")
        assertEquals(1, schema.getInt("version"))
        val file = context.getDatabasePath(TEST_DATABASE)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace(TABLE_NAME_PLACEHOLDER, entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = 1
            fill(db)
        }
    }

    private fun createVersion1Database(rows: List<LegacyRow>) = createVersion1Database { db ->
        rows.forEach { insertVersion1Row(db, it) }
        // A deleted row leaves AUTOINCREMENT's counter higher than any remaining id.
        db.execSQL("INSERT INTO expenses VALUES (500, 1, 'INR', 'OTHER', 'deleted', 0, 0)")
        db.execSQL("DELETE FROM expenses WHERE id = 500")
    }

    /** Opens [TEST_DATABASE] the way the app opens its database, which runs the migration. */
    private fun <T> openWithTheApp(block: (MoneyTrackerDatabase, SupportSQLiteDatabase) -> T): T {
        val database = MoneyTrackerDatabase.create(context, TEST_DATABASE)
        try {
            return block(database, database.openHelper.writableDatabase)
        } finally {
            database.close()
        }
    }

    private fun migratedRows(): List<StoredRow> = openWithTheApp { _, db -> readRows(db) }

    private fun schemaOf(db: SupportSQLiteDatabase): List<String> = buildList {
        db.query("PRAGMA table_info(`expenses`)").use { c ->
            while (c.moveToNext()) {
                add("column ${c.getString(1)} ${c.getString(2)} notNull=${c.getInt(3)} default=${c.getString(4)} pk=${c.getInt(5)}")
            }
        }
        db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'expenses' ORDER BY name").use { c ->
            while (c.moveToNext()) add("index ${c.getString(0)}")
        }
        db.query("PRAGMA index_info(`index_expenses_transaction_epoch_day_id`)").use { c ->
            while (c.moveToNext()) add("index column ${c.getInt(0)} ${c.getString(2)}")
        }
    }

    private data class StoredRow(
        val id: Long,
        val amountMinor: Long,
        val currencyCode: String,
        val category: String,
        val description: String,
        val transactionDate: Long,
        val createdAt: Long,
        val epochDay: Long,
    )

    private fun readRows(db: SupportSQLiteDatabase): List<StoredRow> =
        db.query(
            "SELECT id, amount_minor, currency_code, category, description, transaction_date, created_at, " +
                "transaction_epoch_day FROM expenses ORDER BY id",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(StoredRow(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5), c.getLong(6), c.getLong(7)))
                }
            }
        }

    @Test
    fun migrate1To2_keepsEveryRowAndValue_andAddsTheCalendarDate() {
        createVersion1Database(legacyRows)

        val rows = migratedRows()

        val expected = legacyRows.map {
            StoredRow(it.id, it.amountMinor, it.currencyCode, it.category, it.description, it.transactionDate, it.createdAt, it.expectedDate.toEpochDay())
        }
        assertEquals(expected, rows)
    }

    @Test
    fun migratedSchema_isIdenticalToAFreshInstall_andRecordsVersion2() {
        createVersion1Database(legacyRows)
        val migrated = openWithTheApp { _, db -> schemaOf(db) to db.version }

        val fresh = MoneyTrackerDatabase.create(context, FRESH_DATABASE)
        val freshSchema = try {
            fresh.openHelper.writableDatabase.let { schemaOf(it) to it.version }
        } finally {
            fresh.close()
        }

        assertEquals(freshSchema, migrated)
        assertEquals(2, migrated.second)
        assertTrue(migrated.first.contains("column transaction_epoch_day INTEGER notNull=1 default=0 pk=0"))
        assertTrue(migrated.first.contains("index index_expenses_transaction_epoch_day_id"))
    }

    @Test
    fun migratedDates_areTheOriginalDates_forEveryEntryFromAboveMinus12ToPlus12() {
        createVersion1Database(legacyRows)

        val byId = migratedRows().associateBy { it.id }

        val exact = legacyRows.filter { it.enteredIn !in OUTSIDE_EXACT_RANGE }
        assertTrue(exact.size >= 15)
        exact.forEach { row ->
            assertEquals("${row.enteredIn} ${row.chosenDate}", row.chosenDate, CalendarDate.ofEpochDay(byId.getValue(row.id).epochDay))
        }
        // And every Indian entry, whatever the date.
        assertTrue(legacyRows.filter { it.enteredIn == "Asia/Kolkata" }.all { it.expectedDate == it.chosenDate })
    }

    @Test
    fun entriesFromAbovePlus12_cannotBeToldApartFromMinus11_soTheyAreConvertedOneDayEarly() {
        // 28 Nov entered in NZ summer time and 27 Nov entered in American Samoa were stored as the
        // same instant. Nothing in the row tells them apart, so both get the same date.
        val auckland = legacyRows.single { it.enteredIn == "Pacific/Auckland" }
        val pagoPago = legacyRows.single { it.enteredIn == "Pacific/Pago_Pago" }
        assertEquals(auckland.transactionDate, pagoPago.transactionDate)
        createVersion1Database(listOf(auckland, pagoPago))

        val rows = migratedRows()

        assertEquals(listOf(d(2026, 11, 27).toEpochDay(), d(2026, 11, 27).toEpochDay()), rows.map { it.epochDay })
    }

    @Test
    fun conversionSql_isFloorDivision_forEveryKindOfValue() {
        val values = listOf(
            0L, 1L, -1L, 86_399_999L, 86_400_000L, -86_399_999L, -86_400_000L, -86_400_001L,
            -2_208_988_800_000L, // 1900-01-01T00:00Z
            Long.MAX_VALUE, Long.MIN_VALUE, Long.MIN_VALUE + 1,
        )
        createVersion1Database { db ->
            values.forEachIndexed { index, value ->
                db.execSQL(
                    "INSERT INTO expenses VALUES (?, 1, 'INR', 'OTHER', '', ?, 0)",
                    arrayOf<Any>(index + 1L, value),
                )
            }
        }

        val rows = migratedRows()

        assertEquals(values, rows.map { it.transactionDate })
        assertEquals(values.map { Math.floorDiv(it, 86_400_000L) }, rows.map { it.epochDay })
    }

    @Test
    fun theAppsDatabaseBuilder_upgradesAVersion1File_andTheAppSeesTheSameExpenses() = runBlocking<Unit> {
        createVersion1Database(legacyRows)

        // The same function the app uses to open money_tracker.db, so its migration list is checked.
        val database = MoneyTrackerDatabase.create(context, TEST_DATABASE)
        try {
            val repository = ExpenseRepository(database.expenseDao())
            val expenses = repository.observeExpenses().first()

            assertEquals(legacyRows.size, expenses.size)
            legacyRows.forEach { row ->
                val expense = expenses.single { it.id == row.id }
                assertEquals(
                    Expense(
                        id = row.id,
                        amount = row.amountMinor,
                        currencyCode = row.currencyCode,
                        category = ExpenseCategory.valueOf(row.category),
                        description = row.description,
                        transactionDate = row.expectedDate,
                        transactionTimestamp = row.transactionDate,
                        createdAt = row.createdAt,
                    ),
                    expense,
                )
            }
            // Calendar order, latest first; same date: higher id first.
            val sorted = legacyRows.sortedWith(compareByDescending<LegacyRow> { it.expectedDate }.thenByDescending { it.id })
            assertEquals(sorted.map { it.id }, expenses.map { it.id })

            // New expenses continue after the highest id ever used, as before the upgrade.
            val newId = repository.addExpense(
                Expense(id = 0, amount = 100L, category = ExpenseCategory.OTHER, transactionDate = d(2026, 11, 28), createdAt = 0L),
            )
            assertEquals(501L, newId)
        } finally {
            database.close()
        }
    }

    @Test
    fun withoutAMigration_Room_refusesToOpen_andTheDataIsKept() {
        createVersion1Database(legacyRows)

        // No addMigrations() and no destructive fallback: opening must fail, not wipe the file.
        val unmigrated = Room.databaseBuilder(context, MoneyTrackerDatabase::class.java, TEST_DATABASE).build()
        try {
            assertThrows(IllegalStateException::class.java) { unmigrated.openHelper.writableDatabase }
        } finally {
            unmigrated.close()
        }

        // The file is untouched: still version 1 with every row, so migrating it now loses nothing.
        SQLiteDatabase.openDatabase(context.getDatabasePath(TEST_DATABASE).path, null, SQLiteDatabase.OPEN_READONLY).use {
            assertEquals(1, it.version)
        }
        assertEquals(legacyRows.map { it.id }, migratedRows().map { it.id })
    }

    companion object {
        private const val TEST_DATABASE = "migration-test.db"
        private const val FRESH_DATABASE = "migration-test-fresh.db"
        private const val VERSION_1_SCHEMA = "com.yatha.moneytracker.data.local.MoneyTrackerDatabase/1.json"
        private const val TABLE_NAME_PLACEHOLDER = "\${TABLE_NAME}"

        /** Zones whose entries the conversion cannot recover (offset above +12:00 or at -12:00). */
        private val OUTSIDE_EXACT_RANGE = setOf(
            "Pacific/Auckland", "Pacific/Chatham", "Pacific/Tongatapu", "Pacific/Kiritimati", "Etc/GMT+12",
        )

        /** What version 1 stored: 12:00 on [date] in [zoneId], as epoch milliseconds. */
        fun legacyNoon(date: CalendarDate, zoneId: String): Long =
            GregorianCalendar(TimeZone.getTimeZone(zoneId), Locale.ROOT).apply {
                clear()
                set(date.year, date.month - 1, date.dayOfMonth, 12, 0, 0)
            }.timeInMillis
    }
}
