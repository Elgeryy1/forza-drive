package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Insert
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY startTimestamp DESC")
    fun getAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM track_points WHERE sessionId = :id ORDER BY timestampMs")
    suspend fun getTrackPoints(id: Long): List<TrackPointEntity>

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)
}

@Dao
interface PoiDao {
    @Query("SELECT * FROM pois ORDER BY name COLLATE NOCASE")
    fun getCustomPois(): Flow<List<PoiEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPoi(poi: PoiEntity)

    @Delete
    suspend fun deletePoi(poi: PoiEntity)

    @Query("DELETE FROM pois WHERE id = :id")
    suspend fun deletePoiById(id: String)
}
