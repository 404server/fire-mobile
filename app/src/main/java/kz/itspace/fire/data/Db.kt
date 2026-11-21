package kz.itspace.fire.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kz.itspace.fire.model.Alarm
import kz.itspace.fire.model.EntityRandomizer
import kz.itspace.fire.model.Incident

/** Строка истории вызова. Удаляется вместе с вызовом (CASCADE). */
@Entity(
    foreignKeys = [ForeignKey(entity = Alarm::class, parentColumns = ["id"], childColumns = ["alarmId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("alarmId")],
)
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val alarmId: Int,
    val text: String,
    val at: Long = System.currentTimeMillis(),
)

class Converters {
    @TypeConverter
    fun incidentToString(incident: Incident): String = when (incident) {
        is Incident.Fire -> "F${incident.floor}"
        is Incident.Accident -> "A${incident.injured}"
        is Incident.Medical -> "M${if (incident.critical) 1 else 0}"
    }

    @TypeConverter
    fun stringToIncident(s: String): Incident {
        val n = s.drop(1).toInt()
        return when (s[0]) {
            'F' -> Incident.Fire(n)
            'A' -> Incident.Accident(n)
            else -> Incident.Medical(n == 1)
        }
    }
}

@Dao
interface AlarmDao {
    @Query("SELECT * FROM Alarm")
    fun alarms(): Flow<List<Alarm>>

    @Query("SELECT * FROM Event ORDER BY at DESC, id DESC")
    fun events(): Flow<List<Event>>

    @Query("SELECT * FROM Alarm WHERE id = :id")
    suspend fun get(id: Int): Alarm?

    @Insert
    suspend fun insert(alarm: Alarm): Long

    @Insert
    suspend fun insert(event: Event)

    @Update
    suspend fun update(alarm: Alarm)

    @Query("DELETE FROM Alarm WHERE id = :id")
    suspend fun delete(id: Int)

    @Transaction
    suspend fun add(alarm: Alarm): Int {
        val id = insert(alarm).toInt()
        insert(Event(alarmId = id, text = "Вызов принят", at = alarm.createdAt))
        return id
    }

    @Transaction
    suspend fun change(alarm: Alarm, text: String) {
        update(alarm)
        insert(Event(alarmId = alarm.id, text = text))
    }
}

@Database(entities = [Alarm::class, Event::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AlarmDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "fire.db")
                .addCallback(object : Callback() {
                    // Только при первом создании базы: 3 тестовых вызова.
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        CoroutineScope(Dispatchers.IO).launch {
                            repeat(3) { get(context).dao().add(EntityRandomizer.randomAlarm(id = 0, minutesAgo = 7 - it * 3)) }
                        }
                    }
                })
                .build()
                .also { instance = it }
        }
    }
}
