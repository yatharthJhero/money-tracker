package com.yatha.moneytracker.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs against a real SQLite database held in memory, so nothing is written to the
 * device's storage and every test starts from an empty table.
 */
@RunWith(AndroidJUnit4::class)
class ExpenseDaoTest {

    private lateinit var database: MoneyTrackerDatabase
    private lateinit var dao: ExpenseDao

    @Before
    fun createDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, MoneyTrackerDatabase::class.java).build()
        dao = database.expenseDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun entity(
        id: Long = 0L,
        amountMinor: Long = 12_550L,
        epochDay: Long = JAN_2,
        timestamp: Long = epochDay * DAY_MILLIS + DAY_MILLIS / 2, // 12:00 UTC on that day
        currencyCode: String = "INR",
    ) = ExpenseEntity(
        id = id,
        amountMinor = amountMinor,
        currencyCode = currencyCode,
        category = "FOOD",
        description = "Lunch",
        transactionTimestamp = timestamp,
        transactionEpochDay = epochDay,
        createdAt = CREATED_AT,
    )

    @Test
    fun insert_generatesPositiveIncreasingIds() = runBlocking<Unit> {
        val first = dao.insert(entity())
        val second = dao.insert(entity())

        assertTrue("first id should be positive, was $first", first > 0)
        assertTrue("ids should increase: $first then $second", second > first)
    }

    @Test
    fun insert_thenGetById_returnsTheStoredRow() = runBlocking<Unit> {
        val original = entity(amountMinor = 4_999L)

        val id = dao.insert(original)

        assertEquals(original.copy(id = id), dao.getById(id))
    }

    @Test
    fun ids_areNotReusedAfterDelete() = runBlocking<Unit> {
        val deletedId = dao.insert(entity())
        dao.deleteById(deletedId)

        val nextId = dao.insert(entity())

        assertTrue("id $deletedId must not be reused, got $nextId", nextId > deletedId)
    }

    @Test
    fun insert_withExistingId_failsInsteadOfOverwriting() = runBlocking<Unit> {
        val id = dao.insert(entity(amountMinor = 100L))

        val failure = runCatching { dao.insert(entity(id = id, amountMinor = 999L)) }.exceptionOrNull()

        assertTrue("expected SQLiteConstraintException, got $failure", failure is SQLiteConstraintException)
        assertEquals(100L, dao.getById(id)?.amountMinor)
    }

    @Test
    fun getById_missingRow_returnsNull() = runBlocking<Unit> {
        assertNull(dao.getById(12_345L))
    }

    @Test
    fun largestAmount_isStoredExactly() = runBlocking<Unit> {
        val id = dao.insert(entity(amountMinor = Long.MAX_VALUE))

        assertEquals(Long.MAX_VALUE, dao.getById(id)?.amountMinor)
    }

    @Test
    fun update_existingRow_replacesValues_andReportsOneRow() = runBlocking<Unit> {
        val id = dao.insert(entity(amountMinor = 100L))
        val edited = entity(id = id, amountMinor = 250L, epochDay = JAN_1)

        val updatedRows = dao.update(edited)

        assertEquals(1, updatedRows)
        assertEquals(edited, dao.getById(id))
    }

    @Test
    fun update_missingRow_reportsZeroRows_andInsertsNothing() = runBlocking<Unit> {
        val updatedRows = dao.update(entity(id = 77L))

        assertEquals(0, updatedRows)
        assertEquals(emptyList<ExpenseEntity>(), dao.observeAll().first())
    }

    @Test
    fun deleteById_removesOnlyThatRow() = runBlocking<Unit> {
        val deletedId = dao.insert(entity())
        val keptId = dao.insert(entity())

        val deletedRows = dao.deleteById(deletedId)

        assertEquals(1, deletedRows)
        assertNull(dao.getById(deletedId))
        assertEquals(listOf(keptId), dao.observeAll().first().map { it.id })
    }

    @Test
    fun deleteById_missingRow_reportsZeroRows() = runBlocking<Unit> {
        assertEquals(0, dao.deleteById(12_345L))
    }

    @Test
    fun existsWithCreatedAt_matchesOnlyThatExactInstant_andChangesNothing() = runBlocking<Unit> {
        assertFalse(dao.existsWithCreatedAt(CREATED_AT))
        val id = dao.insert(entity().copy(createdAt = CREATED_AT))
        dao.insert(entity().copy(createdAt = CREATED_AT + 5_000L))
        val before = dao.observeAll().first()

        assertTrue(dao.existsWithCreatedAt(CREATED_AT))
        assertTrue(dao.existsWithCreatedAt(CREATED_AT + 5_000L))
        assertFalse("one millisecond later", dao.existsWithCreatedAt(CREATED_AT + 1L))
        assertFalse("one millisecond earlier", dao.existsWithCreatedAt(CREATED_AT - 1L))
        assertEquals("read-only", before, dao.observeAll().first())

        dao.deleteById(id)
        assertFalse(dao.existsWithCreatedAt(CREATED_AT))
    }

    @Test
    fun observeAll_emptyTable_emitsEmptyList() = runBlocking<Unit> {
        assertEquals(emptyList<ExpenseEntity>(), dao.observeAll().first())
    }

    @Test
    fun observeAll_ordersByCalendarDateDescending_thenIdDescending() = runBlocking<Unit> {
        // Inserted in an order that differs from the expected output.
        val oldest = dao.insert(entity(epochDay = JAN_1))
        val newest = dao.insert(entity(epochDay = JAN_3))
        val tieInsertedFirst = dao.insert(entity(epochDay = JAN_2))
        val tieInsertedSecond = dao.insert(entity(epochDay = JAN_2))

        val ids = dao.observeAll().first().map { it.id }

        assertEquals(listOf(newest, tieInsertedSecond, tieInsertedFirst, oldest), ids)
    }

    @Test
    fun observeAll_followsTheCalendarDate_notTheTimestamp() = runBlocking<Unit> {
        // Migrated version-1 rows keep their old timestamps, which can be in the opposite order:
        // 3 Jan entered at UTC+14 (2 Jan 22:00 UTC) is earlier than 2 Jan entered at UTC-11
        // (2 Jan 23:00 UTC), and a pre-1970 date sorts last.
        val second = dao.insert(entity(epochDay = JAN_2, timestamp = JAN_2 * DAY_MILLIS + 23 * HOUR_MILLIS))
        val third = dao.insert(entity(epochDay = JAN_3, timestamp = JAN_2 * DAY_MILLIS + 22 * HOUR_MILLIS))
        val beforeEpoch = dao.insert(entity(epochDay = -1L, timestamp = Long.MAX_VALUE))

        assertEquals(listOf(third, second, beforeEpoch), dao.observeAll().first().map { it.id })
    }

    @Test
    fun theEpochDay_andTheTimestamp_areStoredExactly() = runBlocking<Unit> {
        val row = entity(epochDay = -25_567L, timestamp = -2_208_967_000_000L) // 1 Jan 1900, a legacy value
        val id = dao.insert(row)

        assertEquals(row.copy(id = id), dao.getById(id))
    }

    @Test
    fun observeAll_emitsAgainWhenTheTableChanges() = runBlocking<Unit> {
        val firstNonEmptyEmission = async(Dispatchers.Default) {
            withTimeout(5_000L) { dao.observeAll().first { it.isNotEmpty() } }
        }

        val id = dao.insert(entity())

        assertEquals(listOf(id), firstNonEmptyEmission.await().map { it.id })
    }

    @Test
    fun observeInDateRange_usesInclusiveStartExclusiveEnd_andFiltersCurrency() = runBlocking<Unit> {
        dao.insert(entity(epochDay = JAN_1 - 1))
        val start = dao.insert(entity(epochDay = JAN_1))
        val endMinusOne = dao.insert(entity(epochDay = JAN_3))
        dao.insert(entity(epochDay = JAN_3 + 1))
        dao.insert(entity(epochDay = JAN_2, currencyCode = "USD"))

        val rows = dao.observeInDateRange(
            startEpochDayInclusive = JAN_1,
            endEpochDayExclusive = JAN_3 + 1,
            currencyCode = "INR",
        ).first()

        assertEquals(listOf(endMinusOne, start), rows.map { it.id })
    }

    @Test
    fun observeInDateRange_reactsWhenAMatchingRowChanges() = runBlocking<Unit> {
        val firstTwoRows = async(Dispatchers.Default) {
            withTimeout(5_000L) {
                dao.observeInDateRange(JAN_1, JAN_3 + 1, "INR").first { it.size == 2 }
            }
        }

        val first = dao.insert(entity(epochDay = JAN_1))
        val second = dao.insert(entity(epochDay = JAN_3))

        assertEquals(listOf(second, first), firstTwoRows.await().map { it.id })
    }

    private companion object {
        // 1, 2 and 3 January 2026 as epoch days.
        const val JAN_1 = 20_454L
        const val JAN_2 = 20_455L
        const val JAN_3 = 20_456L
        const val DAY_MILLIS = 86_400_000L
        const val HOUR_MILLIS = 3_600_000L
        const val CREATED_AT = 1_767_398_400_000L // 3 Jan 2026 00:00 UTC
    }
}
