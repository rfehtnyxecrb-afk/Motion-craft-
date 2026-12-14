package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        SavedAnimationEntity::class,
        SoundFolderEntity::class,
        SoundClipEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MotionCraftDatabase : RoomDatabase() {
    abstract fun motionCraftDao(): MotionCraftDao

    companion object {
        @Volatile
        private var INSTANCE: MotionCraftDatabase? = null

        fun getInstance(context: Context): MotionCraftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MotionCraftDatabase::class.java,
                    "motion_craft.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
