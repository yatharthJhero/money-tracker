package com.yatha.moneytracker.data.local

import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.time.CalendarDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExpenseMapperTest {

    // 1 Jan 2026 (epoch day 20 454). The timestamp is a legacy value, 12:00 IST = 06:30 UTC, and
    // created_at is the next day: all deliberately different so a swap is caught.
    private val transactionDate = CalendarDate(2026, 1, 1)
    private val transactionEpochDay = 20_454L
    private val transactionTimestamp = 1_767_249_000_000L
    private val createdAt = 1_767_312_000_000L

    private val expense = Expense(
        id = 42L,
        amount = 12_550L,
        currencyCode = "USD",
        category = ExpenseCategory.HEALTH,
        description = "Pharmacy",
        transactionDate = transactionDate,
        transactionTimestamp = transactionTimestamp,
        createdAt = createdAt,
    )

    private val entity = ExpenseEntity(
        id = 42L,
        amountMinor = 12_550L,
        currencyCode = "USD",
        category = "HEALTH",
        description = "Pharmacy",
        transactionTimestamp = transactionTimestamp,
        transactionEpochDay = transactionEpochDay,
        createdAt = createdAt,
    )

    @Test
    fun toEntity_copiesEveryField() {
        assertEquals(entity, expense.toEntity())
    }

    @Test
    fun toDomain_copiesEveryField() {
        assertEquals(expense, entity.toDomain())
    }

    @Test
    fun roundTrip_isLossless_forEveryCategory() {
        ExpenseCategory.entries.forEach { category ->
            val original = expense.copy(category = category)

            assertEquals(original, original.toEntity().toDomain())
        }
    }

    @Test
    fun category_isStoredByName_notOrdinal() {
        ExpenseCategory.entries.forEach { category ->
            assertEquals(category.name, expense.copy(category = category).toEntity().category)
        }
    }

    @Test
    fun amountBoundaries_arePreservedExactly() {
        // 1 paisa, ₹9,99,99,999.99 and the largest representable amount.
        listOf(1L, 9_999_999_999L, Long.MAX_VALUE).forEach { amount ->
            val original = expense.copy(amount = amount)

            assertEquals(amount, original.toEntity().amountMinor)
            assertEquals(amount, original.toEntity().toDomain().amount)
        }
    }

    @Test
    fun currency_isPreservedAsGiven() {
        listOf("INR", "USD", "EUR").forEach { currency ->
            assertEquals(currency, expense.copy(currencyCode = currency).toEntity().toDomain().currencyCode)
        }
    }

    @Test
    fun emptyDescription_isPreserved() {
        val original = expense.copy(description = "")

        assertEquals("", original.toEntity().toDomain().description)
    }

    @Test
    fun newExpense_keepsZeroId_soTheDatabaseGeneratesOne() {
        assertEquals(0L, expense.copy(id = 0L).toEntity().id)
    }

    @Test
    fun toDomain_unknownCategory_failsLoudly() {
        assertThrows(IllegalStateException::class.java) {
            entity.copy(category = "TRAVEL").toDomain()
        }
    }

    @Test
    fun toDomain_categoryNameIsCaseSensitive() {
        assertThrows(IllegalStateException::class.java) {
            entity.copy(category = "health").toDomain()
        }
    }

    @Test
    fun theDate_isReadFromTheEpochDay_notFromTheTimestamp() {
        // A legacy row entered in NZ summer time and migrated by floorDiv: its timestamp is 23:00
        // UTC on 27 Nov, and the epoch day says 27 Nov. A different epoch day must win.
        val row = entity.copy(transactionTimestamp = 1_795_820_400_000L, transactionEpochDay = 20_785L)

        assertEquals(CalendarDate(2026, 11, 28), row.toDomain().transactionDate)
        assertEquals(1_795_820_400_000L, row.toDomain().transactionTimestamp)
    }

    @Test
    fun monthEnds_yearEnds_andLeapDays_roundTripExactly() {
        listOf(
            CalendarDate(2026, 1, 31), CalendarDate(2026, 2, 28), CalendarDate(2028, 2, 29),
            CalendarDate(2026, 12, 31), CalendarDate(2027, 1, 1), CalendarDate(1969, 12, 31), CalendarDate(1900, 1, 1),
        ).forEach { date ->
            val original = expense.copy(transactionDate = date)
            assertEquals(date.toEpochDay(), original.toEntity().transactionEpochDay)
            assertEquals(original, original.toEntity().toDomain())
        }
    }

    @Test
    fun toDomain_epochDayOutsideTheSupportedYears_failsLoudly() {
        assertThrows(IllegalArgumentException::class.java) {
            entity.copy(transactionEpochDay = Long.MAX_VALUE / 2).toDomain()
        }
    }

    @Test
    fun toDomain_nonPositiveStoredAmount_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            entity.copy(amountMinor = 0L).toDomain()
        }
    }
}
