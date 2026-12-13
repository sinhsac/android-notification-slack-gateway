package com.gng.gateway.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [NotificationEventEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
}
