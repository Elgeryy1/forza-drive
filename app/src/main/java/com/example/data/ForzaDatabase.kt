package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SessionEntity::class, TrackPointEntity::class, PoiEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ForzaDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun poiDao(): PoiDao

    companion object {
        @Volatile private var instance: ForzaDatabase? = null

        fun get(context: Context): ForzaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForzaDatabase::class.java,
                    "forza_drive.db"
                ).build().also { instance = it }
            }
        }
    }
}
