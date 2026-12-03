package com.saeedgolchin.pasin.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.saeedgolchin.pasin.model.SnoozeItem
import androidx.room.Update
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.model.AlarmGroup
import com.saeedgolchin.pasin.model.TaskItem
import com.saeedgolchin.pasin.model.TodoList
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    fun observeAlarms(): Flow<List<AlarmItem>>

    @Query("SELECT * FROM alarms")
    suspend fun getAll(): List<AlarmItem>

    @Query("SELECT * FROM alarms WHERE enabled = 1")
    suspend fun getEnabledAlarms(): List<AlarmItem>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AlarmItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alarm: AlarmItem): Long

    @Update
    suspend fun update(alarm: AlarmItem)

    @Delete
    suspend fun delete(alarm: AlarmItem)

    @Query("UPDATE alarms SET alarmGroupId=0 WHERE alarmGroupId=:groupId")
    suspend fun ungroup(groupId:Long)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY id DESC")
    fun observeTasks(): Flow<List<TaskItem>>

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskItem>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TaskItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskItem): Long

    @Update
    suspend fun update(task: TaskItem)

    @Query("UPDATE tasks SET listId = 0 WHERE listId = :id")
    suspend fun moveToInbox(id: Long)

    @Delete
    suspend fun delete(task: TaskItem)
}

@Dao
interface SnoozeDao {
    @Query("SELECT * FROM snoozes")
    fun observe(): Flow<List<SnoozeItem>>

    @Query("SELECT * FROM snoozes")
    suspend fun getAll(): List<SnoozeItem>

    @Query("SELECT * FROM snoozes WHERE kind = :kind AND itemId = :id")
    suspend fun get(kind: String, id: Long): SnoozeItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SnoozeItem)

    @Query("DELETE FROM snoozes WHERE kind = :kind AND itemId = :id")
    suspend fun delete(kind: String, id: Long)
}

@Dao
interface TodoListDao {
    @Query("SELECT * FROM todo_lists ORDER BY name COLLATE NOCASE")
    fun observeLists(): Flow<List<TodoList>>
    @Insert
    suspend fun insert(list: TodoList): Long
    @Update
    suspend fun update(list: TodoList)
    @Delete
    suspend fun delete(list: TodoList)
}

@Dao
interface AlarmGroupDao {
    @Query("SELECT * FROM alarm_groups ORDER BY name COLLATE NOCASE")
    fun observe():Flow<List<AlarmGroup>>
    @Query("SELECT * FROM alarm_groups")
    suspend fun getAll():List<AlarmGroup>
    @Insert suspend fun insert(group:AlarmGroup):Long
    @Update suspend fun update(group:AlarmGroup)
    @Query("DELETE FROM alarm_groups WHERE id=:id") suspend fun delete(id:Long)
}

@Database(entities = [AlarmItem::class, TaskItem::class, SnoozeItem::class, TodoList::class, AlarmGroup::class], version = 9, exportSchema = false)
abstract class PasinDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmGroupDao(): AlarmGroupDao
    abstract fun taskDao(): TaskDao
    abstract fun snoozeDao(): SnoozeDao
    abstract fun todoListDao(): TodoListDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN soundUri TEXT")
                db.execSQL("ALTER TABLE alarms ADD COLUMN vibration INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE alarms ADD COLUMN gradualVolume INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE alarms ADD COLUMN volumePercent INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE alarms ADD COLUMN ringMinutes INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE alarms ADD COLUMN dateEpochDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN skipEpochDay INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN paused INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN skippedDaysCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS snoozes (kind TEXT NOT NULL, itemId INTEGER NOT NULL, triggerAt INTEGER NOT NULL, PRIMARY KEY(kind,itemId))")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN snoozeLimit INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE alarms ADD COLUMN advanceMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE snoozes ADD COLUMN count INTEGER NOT NULL DEFAULT 1")
            }
        }

        // Old UI implicitly enabled auto-delete on creation. There is no stored
        // distinction between an implicit default and an explicit choice.
        // Preserve all existing alarms, allowing users to opt in again.
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE alarms SET autoDeleteOnce = 0 WHERE autoDeleteOnce = 1")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN explicitDate INTEGER NOT NULL DEFAULT 0")
                // Preserve all scheduled dates. Only clearly distant dates are treated as deliberate.
                val tomorrow = java.time.LocalDate.now().plusDays(1).toEpochDay()
                db.execSQL("UPDATE alarms SET explicitDate = 1 WHERE dateEpochDay > ?", arrayOf<Any>(tomorrow))
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN dueEpochDay INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN reminderEpochDay INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN completedEpochDay INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN important INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN myDayEpochDay INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN listId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN stepsData TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatRule TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatInterval INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE TABLE IF NOT EXISTS todo_lists (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
                db.execSQL("UPDATE tasks SET dueEpochDay=startDateEpochDay WHERE totalDays<=1")
                db.execSQL("UPDATE tasks SET reminderEpochDay=startDateEpochDay WHERE totalDays<=1 AND scheduledHour IS NOT NULL AND scheduledMinute IS NOT NULL")
                db.execSQL("UPDATE tasks SET completedEpochDay=startDateEpochDay WHERE totalDays<=1 AND trim(completedDaysCsv)<>''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6,7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN repeatMode TEXT NOT NULL DEFAULT 'weekly'")
                db.execSQL("ALTER TABLE alarms ADD COLUMN repeatAnchorEpochDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN cycleOnDays INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE alarms ADD COLUMN cycleOffDays INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE alarms ADD COLUMN overrideEpochDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN overrideMinuteOfDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN lastOccurrenceEpochDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN flexibleSnooze INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN speakLabel INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_7_8=object:Migration(7,8) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN alarmGroupId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN pauseUntilEpochDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN exceptionDaysCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE alarms ADD COLUMN randomSoundsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeCheck INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN stopMethod TEXT NOT NULL DEFAULT 'slide'")
                db.execSQL("CREATE TABLE IF NOT EXISTS alarm_groups (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
            }
        }

        // A null sound in previous releases meant Classic. Preserve existing choices.
        private val MIGRATION_8_9=object:Migration(8,9) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("UPDATE alarms SET soundUri='pasin:classic' WHERE soundUri IS NULL")
            }
        }

        @Volatile
        private var INSTANCE: PasinDatabase? = null

        fun getInstance(context: Context): PasinDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PasinDatabase::class.java,
                    "pasin.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).build().also { INSTANCE = it }
            }
    }
}
