package io.github.vedarathna.sociallink.data

import android.content.Context
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver

/**
 * One record on the phone.
 * [data] is what the user sees. [base] is the version that is in Google Drive (null = not there yet).
 * [dirty] = there is a change that is not in Drive. [error] marks a deleted record that may never have reached Drive;
 * the name is from the time when a server could refuse a change.
 */
@Entity(tableName = "records", indices = [Index("dirty")])
data class RecordRow(
    @PrimaryKey val id: String,
    val data: String,
    val base: String?,
    val dirty: Boolean,
    val deleted: Boolean = false,
    val error: String? = null,
)

@Dao
interface RecordDao {
    @Query("SELECT * FROM records") suspend fun all(): List<RecordRow>
    @Query("SELECT * FROM records WHERE id = :id") suspend fun get(id: String): RecordRow?
    @Query("SELECT * FROM records WHERE dirty = 1") suspend fun dirty(): List<RecordRow>
    @Upsert suspend fun upsert(rows: List<RecordRow>)
    @Query("DELETE FROM records WHERE id = :id") suspend fun remove(id: String)
    @Query("DELETE FROM records") suspend fun clear()

    /** Saves [rows] and removes [gone] together, so a crash cannot leave half a change. */
    @Transaction suspend fun apply(rows: List<RecordRow>, gone: List<String>) { upsert(rows); gone.forEach { remove(it) } }
}

@Database(entities = [RecordRow::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun records(): RecordDao
    companion object {
        fun open(context: Context, name: String? = "sociallink.db"): AppDb =
            (if (name == null) Room.inMemoryDatabaseBuilder<AppDb>(context) else Room.databaseBuilder<AppDb>(context, name))
                .setDriver(AndroidSQLiteDriver()).build()
    }
}
