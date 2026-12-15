package com.flytodo.android.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedBookEntity::class,
        CachedEventEntity::class,
        CachedTodoEntity::class,
        DraftEventEntity::class,
        ScheduledReminderEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class FlyTodoDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun eventDao(): EventDao
    abstract fun todoDao(): TodoDao
    abstract fun draftDao(): DraftDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        private const val DB_NAME = "flytodo_app.db"

        fun create(context: Context): FlyTodoDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                FlyTodoDatabase::class.java,
                DB_NAME,
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
