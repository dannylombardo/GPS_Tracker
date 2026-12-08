package com.dannylombardo.gpstracker.racing

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** A saved performance run. Metrics and trace are packed text (see [RacingCodec]). */
@Entity(tableName = "race_runs")
data class RaceRun(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val carId: Long?,
    /** "drag" for a standing start, or a roll-on metric id like "80-120kmh". */
    val mode: String,
    val rollout: Boolean,
    val metrics: String,
    val trace: String,
    val peakSpeed: Double,
    val peakG: Double,
    val gradePercent: Double?,
    val gpsHz: Double,
    val speedAccuracy: Double?,
    val accuracy: Double?,
    val satellites: Int?,
    val accelUsed: Boolean,
    val distance: Double,
    val duration: Double,
)

/** A track: its start/finish line, any split lines, and the best lap ever driven there. */
@Entity(tableName = "tracks")
data class RaceTrack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val lat: Double,
    val lon: Double,
    val bearing: Double?,
    val halfWidth: Double = 25.0,
    val splits: String = "",
    val bestLapTime: Double? = null,
    val bestLapPath: String? = null,
    val createdAt: Long,
)

@Entity(tableName = "lap_sessions", indices = [Index("trackId")])
data class LapSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: Long,
    val startedAt: Long,
    val endedAt: Long? = null,
    val carId: Long?,
)

@Entity(tableName = "laps", indices = [Index("sessionId"), Index("trackId")])
data class LapRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val trackId: Long,
    val number: Int,
    val time: Double,
    val sectors: String,
    val topSpeed: Double,
    val minSpeed: Double,
    val finishedAt: Long,
)

@Dao
interface RacingDao {
    @Query("SELECT * FROM race_runs ORDER BY startedAt DESC")
    fun observeRuns(): Flow<List<RaceRun>>

    @Insert
    suspend fun insertRun(run: RaceRun): Long

    @Query("DELETE FROM race_runs WHERE id = :id")
    suspend fun deleteRun(id: Long)

    @Query("SELECT * FROM tracks ORDER BY name COLLATE NOCASE")
    fun observeTracks(): Flow<List<RaceTrack>>

    @Query("SELECT * FROM tracks")
    suspend fun tracks(): List<RaceTrack>

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun track(id: Long): RaceTrack?

    @Insert
    suspend fun insertTrack(track: RaceTrack): Long

    @Update
    suspend fun updateTrack(track: RaceTrack)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteTrack(id: Long)

    @Query("DELETE FROM laps WHERE trackId = :id")
    suspend fun deleteTrackLaps(id: Long)

    @Query("DELETE FROM lap_sessions WHERE trackId = :id")
    suspend fun deleteTrackSessions(id: Long)

    @Query("SELECT * FROM lap_sessions ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<LapSession>>

    @Insert
    suspend fun insertSession(session: LapSession): Long

    @Query("UPDATE lap_sessions SET endedAt = :at WHERE id = :id")
    suspend fun endSession(id: Long, at: Long)

    @Query("DELETE FROM lap_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM laps WHERE sessionId = :id")
    suspend fun deleteSessionLaps(id: Long)

    @Query("SELECT * FROM laps ORDER BY finishedAt")
    fun observeLaps(): Flow<List<LapRecord>>

    @Insert
    suspend fun insertLap(lap: LapRecord): Long
}

/** Racing gets its own database, like the garage, so the drive database never needs migrating for it. */
@Database(
    entities = [RaceRun::class, RaceTrack::class, LapSession::class, LapRecord::class],
    version = 1,
    exportSchema = true,
)
abstract class RacingDatabase : RoomDatabase() {
    abstract fun dao(): RacingDao

    companion object {
        const val NAME = "racing.db"

        @Volatile
        private var instance: RacingDatabase? = null

        fun get(context: Context): RacingDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, RacingDatabase::class.java, NAME)
                    .build().also { instance = it }
            }
    }
}
