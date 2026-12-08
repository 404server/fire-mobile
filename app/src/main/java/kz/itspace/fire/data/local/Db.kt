package kz.itspace.fire.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kz.itspace.fire.model.CallStatus

@Entity(tableName = "station")
data class StationEntity(@PrimaryKey val id: Long, val name: String, val address: String)

@Entity(tableName = "truck")
data class TruckEntity(@PrimaryKey val id: Long, val plateNumber: String, val model: String, val waterCapacity: Int)

@Entity(
    tableName = "brigade",
    foreignKeys = [
        ForeignKey(StationEntity::class, ["id"], ["stationId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TruckEntity::class, ["id"], ["truckId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("stationId"), Index("truckId")],
)
data class BrigadeEntity(@PrimaryKey val id: Long, val name: String, val crewSize: Int, val stationId: Long, val truckId: Long?)

@Entity(tableName = "fire_call")
data class CallEntity(
    /** id с сервера; у офлайн-вызовов временный отрицательный id до синхронизации. */
    @PrimaryKey val id: Long,
    val address: String,
    val callerPhone: String?,
    val description: String?,
    val status: CallStatus,
    val createdAt: Long,
    val pending: Boolean = false,
)

/** Связь many-to-many «вызов ↔ бригады» (на сервере — таблица call_brigade). */
@Entity(
    tableName = "call_brigade",
    primaryKeys = ["callId", "brigadeId"],
    foreignKeys = [
        ForeignKey(CallEntity::class, ["id"], ["callId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(BrigadeEntity::class, ["id"], ["brigadeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("brigadeId")],
)
data class CallBrigadeRef(val callId: Long, val brigadeId: Long)

data class BrigadeWithDetails(
    @Embedded val brigade: BrigadeEntity,
    @Relation(parentColumn = "stationId", entityColumn = "id") val station: StationEntity,
    @Relation(parentColumn = "truckId", entityColumn = "id") val truck: TruckEntity?,
)

data class CallWithBrigades(
    @Embedded val call: CallEntity,
    @Relation(
        entity = BrigadeEntity::class,
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(CallBrigadeRef::class, parentColumn = "callId", entityColumn = "brigadeId"),
    )
    val brigades: List<BrigadeWithDetails>,
)

/** Набор строк, который пишется в базу одной транзакцией. */
data class Rows(
    val stations: List<StationEntity> = emptyList(),
    val trucks: List<TruckEntity> = emptyList(),
    val brigades: List<BrigadeEntity> = emptyList(),
    val calls: List<CallEntity> = emptyList(),
    val refs: List<CallBrigadeRef> = emptyList(),
)

@Dao
interface FireDao {
    @Query("SELECT * FROM station ORDER BY id")
    fun stations(): Flow<List<StationEntity>>

    @Query("SELECT * FROM truck ORDER BY id")
    fun trucks(): Flow<List<TruckEntity>>

    @Transaction
    @Query("SELECT * FROM brigade ORDER BY stationId, id")
    fun brigades(): Flow<List<BrigadeWithDetails>>

    @Transaction
    @Query("SELECT * FROM fire_call")
    fun calls(): Flow<List<CallWithBrigades>>

    @Query("SELECT * FROM fire_call WHERE pending = 1 ORDER BY createdAt")
    suspend fun pendingCalls(): List<CallEntity>

    @Query("SELECT id FROM fire_call WHERE pending = 0")
    suspend fun syncedCallIds(): List<Long>

    @Upsert suspend fun upsertStations(rows: List<StationEntity>)
    @Upsert suspend fun upsertTrucks(rows: List<TruckEntity>)
    @Upsert suspend fun upsertBrigades(rows: List<BrigadeEntity>)
    @Upsert suspend fun upsertCalls(rows: List<CallEntity>)
    @Upsert suspend fun upsertRefs(rows: List<CallBrigadeRef>)

    @Query("DELETE FROM station WHERE id NOT IN (:keep)") suspend fun deleteStationsExcept(keep: List<Long>)
    @Query("DELETE FROM truck WHERE id NOT IN (:keep)") suspend fun deleteTrucksExcept(keep: List<Long>)
    @Query("DELETE FROM brigade WHERE id NOT IN (:keep)") suspend fun deleteBrigadesExcept(keep: List<Long>)
    @Query("DELETE FROM fire_call WHERE pending = 0 AND id NOT IN (:keep)") suspend fun deleteSyncedCallsExcept(keep: List<Long>)
    @Query("DELETE FROM call_brigade WHERE callId IN (:callIds)") suspend fun deleteRefs(callIds: List<Long>)
    @Query("DELETE FROM fire_call WHERE id = :id") suspend fun deleteCall(id: Long)
    @Query("DELETE FROM fire_call") suspend fun deleteAllCalls()

    /** Upsert (а не REPLACE): REPLACE делает DELETE+INSERT и каскадно стёр бы связи. */
    @Transaction
    suspend fun save(rows: Rows) {
        upsertStations(rows.stations)
        upsertTrucks(rows.trucks)
        upsertBrigades(rows.brigades)
        upsertCalls(rows.calls)
        deleteRefs(rows.calls.map { it.id })
        upsertRefs(rows.refs)
    }

    /** Полная синхронизация справочника: всё, чего больше нет на сервере, удаляется. */
    @Transaction
    suspend fun replaceCatalog(rows: Rows) {
        save(rows)
        deleteBrigadesExcept(rows.brigades.map { it.id })
        deleteTrucksExcept(rows.trucks.map { it.id })
        deleteStationsExcept(rows.stations.map { it.id })
    }

    /** Полная синхронизация вызовов; неотправленные офлайн-вызовы не трогаем. */
    @Transaction
    suspend fun replaceCalls(rows: Rows) {
        save(rows)
        deleteSyncedCallsExcept(rows.calls.map { it.id })
    }

    /** Офлайн-вызов принят сервером: временная запись заменяется настоящей. */
    @Transaction
    suspend fun replacePending(tempId: Long, rows: Rows) {
        deleteCall(tempId)
        save(rows)
    }
}

@Database(
    entities = [StationEntity::class, TruckEntity::class, BrigadeEntity::class, CallEntity::class, CallBrigadeRef::class],
    version = 2,
)
abstract class FireDb : RoomDatabase() {
    abstract fun dao(): FireDao

    companion object {
        /** v1 → v2: появилась очередь офлайн-вызовов (столбец pending). Кэш и неотправленные вызовы сохраняются. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fire_call ADD COLUMN pending INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): FireDb =
            Room.databaseBuilder(context, FireDb::class.java, "fire-cache.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
