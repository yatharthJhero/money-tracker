package com.yatha.moneytracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Data access object for the `expenses` table.
 *
 * All one-shot operations are `suspend` functions; Room runs them off the main thread.
 * [observeAll] returns a [Flow] that re-emits whenever the table changes.
 */
@Dao
interface ExpenseDao {

    /**
     * Inserts a new row and returns the id SQLite generated for it.
     *
     * [expense] must have `id == 0` so the database assigns the key. Inserting an id that
     * already exists fails with a constraint error instead of overwriting the row.
     */
    @Insert
    suspend fun insert(expense: ExpenseEntity): Long

    /**
     * Replaces the row whose id matches [expense]. Returns the number of rows updated:
     * `1` on success, `0` if no row has that id.
     */
    @Update
    suspend fun update(expense: ExpenseEntity): Int

    /** Deletes the row with [id]. Returns `1` if a row was deleted, `0` if none existed. */
    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    /** Returns the row with [id], or `null` if there is none. */
    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: Long): ExpenseEntity?

    /**
     * Whether any row has exactly this `created_at` value. Read-only. Used after process death to
     * find out whether a save that was running had finished (see ExpenseViewModel).
     */
    @Query("SELECT EXISTS(SELECT 1 FROM expenses WHERE created_at = :createdAt)")
    suspend fun existsWithCreatedAt(createdAt: Long): Boolean

    /**
     * Observes every expense, latest calendar date first.
     *
     * Ordered by `transaction_epoch_day`, never by the `transaction_date` instant, so the order
     * is the calendar order whatever time zone each expense was entered in. Rows on the same
     * date are ordered by `id` descending (most recently inserted first). Because `id` is
     * unique, the order is fully deterministic.
     */
    @Query("SELECT * FROM expenses ORDER BY transaction_epoch_day DESC, id DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    /**
     * Observes one currency inside an epoch-day range. The upper bound is exclusive so adjacent
     * months cannot overlap. Rows, rather than SQLite SUM values, are returned intentionally:
     * SQLite integer SUM throws on 64-bit overflow, while the domain layer aggregates exactly
     * with BigInteger.
     */
    @Query(
        """
        SELECT * FROM expenses
        WHERE transaction_epoch_day >= :startEpochDayInclusive
          AND transaction_epoch_day < :endEpochDayExclusive
          AND currency_code = :currencyCode
        ORDER BY transaction_epoch_day DESC, id DESC
        """,
    )
    fun observeInDateRange(
        startEpochDayInclusive: Long,
        endEpochDayExclusive: Long,
        currencyCode: String,
    ): Flow<List<ExpenseEntity>>
}
