package com.corelearnly.brain.outbox

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.corelearnly.brain.core.BrainJson
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.KSerializer

/** Every outbox's rows in one table, told apart by `kind`; the payload is JSON. */
@Entity(tableName = "outbox")
data class OutboxRow(
    @PrimaryKey val id: String,
    val kind: String,
    val payload: String,
    val attempts: Int,
    val nextAttemptAt: Long,
    val state: String,
    val lastError: String?,
    val lastCode: String?,
)

/** Something added with a day or week, waiting for Brain to make it an item (website local/planned.ts). */
@Entity(tableName = "planned")
data class PlannedRow(
    @PrimaryKey val captureId: String,
    val day: String?,
    val week: String?,
    val text: String,
    val addedOn: String,
)

@Dao
interface OutboxDao {
    @Query("SELECT * FROM outbox WHERE kind = :kind ORDER BY id")
    suspend fun all(kind: String): List<OutboxRow>

    @Upsert
    suspend fun put(row: OutboxRow)

    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM planned ORDER BY captureId")
    fun planned(): Flow<List<PlannedRow>>

    @Upsert
    suspend fun putPlanned(row: PlannedRow)

    @Query("DELETE FROM planned WHERE captureId = :captureId")
    suspend fun deletePlanned(captureId: String)

    @Query("DELETE FROM planned WHERE addedOn < :before")
    suspend fun prunePlanned(before: String)

    @Query("DELETE FROM outbox")
    suspend fun clearOutbox()

    @Query("DELETE FROM planned")
    suspend fun clearPlanned()
}

@Database(entities = [OutboxRow::class, PlannedRow::class], version = 1, exportSchema = true)
abstract class BrainDb : RoomDatabase() {
    abstract fun dao(): OutboxDao

    companion object {
        fun open(context: Context): BrainDb =
            Room.databaseBuilder(context, BrainDb::class.java, "brain.db").build()
    }
}

class RoomStore<P>(private val dao: OutboxDao, private val kind: String, private val s: KSerializer<P>) : EntryStore<P> {
    override suspend fun all() = dao.all(kind).map {
        Entry(
            id = it.id,
            payload = BrainJson.decodeFromString(s, it.payload),
            attempts = it.attempts,
            nextAttemptAt = it.nextAttemptAt,
            state = if (it.state == "rejected") EntryState.Rejected else EntryState.Pending,
            lastError = it.lastError,
            lastCode = it.lastCode,
        )
    }

    override suspend fun put(e: Entry<P>) = dao.put(
        OutboxRow(
            id = e.id, kind = kind, payload = BrainJson.encodeToString(s, e.payload), attempts = e.attempts,
            nextAttemptAt = e.nextAttemptAt, state = if (e.state == EntryState.Rejected) "rejected" else "pending",
            lastError = e.lastError, lastCode = e.lastCode,
        ),
    )

    override suspend fun delete(id: String) = dao.delete(id)
}
