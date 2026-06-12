package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimestamp: Long,
    val endTimestamp: Long,
    val maxSpeedKmh: Float,
    val totalDistanceM: Float,
    val topGear: Int,
    val avgSpeedKmh: Float,
    val destinationName: String?,
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestampMs: Long,
    val posX: Float,
    val posZ: Float,
    val speedKmh: Float,
    val gear: Int,
    val throttle: Int,
    val brake: Int,
)

@Entity(tableName = "pois")
data class PoiEntity(
    @PrimaryKey val id: String,
    val name: String,
    val x: Float,
    val z: Float,
    val roadName: String = "",
    val isCustom: Boolean = true,
)
