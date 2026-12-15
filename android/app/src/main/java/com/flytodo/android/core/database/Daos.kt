package com.flytodo.android.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM cached_books WHERE profile_id = :profileId ORDER BY is_default DESC, sort_order ASC")
    fun observeBooks(profileId: String): Flow<List<CachedBookEntity>>

    @Query("SELECT * FROM cached_books WHERE profile_id = :profileId ORDER BY is_default DESC, sort_order ASC")
    suspend fun getBooks(profileId: String): List<CachedBookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(books: List<CachedBookEntity>)

    @Query("DELETE FROM cached_books WHERE profile_id = :profileId")
    suspend fun clearProfile(profileId: String)

    @Transaction
    suspend fun replaceProfileBooks(profileId: String, books: List<CachedBookEntity>) {
        clearProfile(profileId)
        if (books.isNotEmpty()) upsertAll(books)
    }
}

@Dao
interface EventDao {
    @Query(
        "SELECT * FROM cached_events WHERE profile_id = :profileId AND book_id = :bookId AND entry_type = 'event' AND is_archived = :isArchived ORDER BY created_at_iso DESC"
    )
    fun observeBookEvents(
        profileId: String,
        bookId: String,
        isArchived: Boolean,
    ): Flow<List<CachedEventEntity>>

    @Query(
        "SELECT * FROM cached_events WHERE profile_id = :profileId AND book_id = :bookId AND entry_type = 'note' ORDER BY created_at_iso DESC"
    )
    fun observeBookNotes(
        profileId: String,
        bookId: String,
    ): Flow<List<CachedEventEntity>>

    @Query(
        "SELECT * FROM cached_events WHERE profile_id = :profileId AND entry_type = 'note' ORDER BY created_at_iso DESC"
    )
    fun observeAllNotes(profileId: String): Flow<List<CachedEventEntity>>

    @Query("SELECT * FROM cached_events WHERE profile_id = :profileId AND event_id = :eventId LIMIT 1")
    suspend fun getEvent(profileId: String, eventId: String): CachedEventEntity?

    @Query(
        "SELECT event_id FROM cached_events WHERE profile_id = :profileId AND ai_status IN ('pending', 'processing')"
    )
    suspend fun getPendingAiEventIds(profileId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(events: List<CachedEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: CachedEventEntity)

    @Query("DELETE FROM cached_events WHERE profile_id = :profileId AND event_id = :eventId")
    suspend fun deleteEvent(profileId: String, eventId: String)

    @Query("DELETE FROM cached_events WHERE profile_id = :profileId AND book_id = :bookId AND entry_type = 'event' AND is_archived = :isArchived")
    suspend fun clearBookEvents(profileId: String, bookId: String, isArchived: Boolean)

    @Query("DELETE FROM cached_events WHERE profile_id = :profileId AND book_id = :bookId AND entry_type = 'note'")
    suspend fun clearBookNotes(profileId: String, bookId: String)

    @Query("DELETE FROM cached_events WHERE profile_id = :profileId AND entry_type = 'note'")
    suspend fun clearProfileNotes(profileId: String)

    @Query("DELETE FROM cached_events WHERE profile_id = :profileId")
    suspend fun clearProfile(profileId: String)

    @Transaction
    suspend fun replaceBookEvents(
        profileId: String,
        bookId: String,
        isArchived: Boolean,
        events: List<CachedEventEntity>,
    ) {
        clearBookEvents(profileId, bookId, isArchived)
        if (events.isNotEmpty()) upsertAll(events)
    }

    @Transaction
    suspend fun replaceBookNotes(
        profileId: String,
        bookId: String,
        notes: List<CachedEventEntity>,
    ) {
        clearBookNotes(profileId, bookId)
        if (notes.isNotEmpty()) upsertAll(notes)
    }

    @Transaction
    suspend fun replaceProfileNotes(
        profileId: String,
        notes: List<CachedEventEntity>,
    ) {
        clearProfileNotes(profileId)
        if (notes.isNotEmpty()) upsertAll(notes)
    }
}

@Dao
interface TodoDao {
    @Query("SELECT * FROM cached_todos WHERE profile_id = :profileId ORDER BY updated_at_ms DESC")
    fun observeAllTodos(profileId: String): Flow<List<CachedTodoEntity>>

    @Query("SELECT * FROM cached_todos WHERE profile_id = :profileId")
    suspend fun getAllTodos(profileId: String): List<CachedTodoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(todos: List<CachedTodoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(todo: CachedTodoEntity)

    @Query("DELETE FROM cached_todos WHERE profile_id = :profileId AND todo_id = :todoId")
    suspend fun deleteTodo(profileId: String, todoId: String)

    @Query("SELECT todo_id FROM cached_todos WHERE profile_id = :profileId AND event_id = :eventId")
    suspend fun getTodoIdsByEvent(profileId: String, eventId: String): List<String>

    @Query("DELETE FROM cached_todos WHERE profile_id = :profileId AND event_id = :eventId")
    suspend fun deleteByEvent(profileId: String, eventId: String)

    @Query("DELETE FROM cached_todos WHERE profile_id = :profileId")
    suspend fun clearProfile(profileId: String)

    @Transaction
    suspend fun replaceProfileTodos(profileId: String, todos: List<CachedTodoEntity>) {
        clearProfile(profileId)
        if (todos.isNotEmpty()) upsertAll(todos)
    }
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM draft_events WHERE profile_id = :profileId ORDER BY created_at DESC")
    fun observeDrafts(profileId: String): Flow<List<DraftEventEntity>>

    @Query("SELECT COUNT(*) FROM draft_events WHERE profile_id = :profileId AND status != 'SYNCED'")
    fun observePendingCount(profileId: String): Flow<Int>

    @Query("SELECT * FROM draft_events WHERE draft_id = :draftId LIMIT 1")
    suspend fun getDraft(draftId: String): DraftEventEntity?

    @Query("SELECT draft_id FROM draft_events")
    suspend fun getAllDraftIds(): List<String>

    @Query(
        "SELECT * FROM draft_events WHERE profile_id = :profileId AND status IN ('QUEUED', 'FAILED_RETRYABLE') ORDER BY created_at ASC"
    )
    suspend fun getUploadableDrafts(profileId: String): List<DraftEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: DraftEventEntity)

    @Query(
        "UPDATE draft_events SET status = :status, retry_count = :retryCount, last_error = :lastError, updated_at = :updatedAt WHERE draft_id = :draftId"
    )
    suspend fun updateStatus(
        draftId: String,
        status: String,
        retryCount: Int,
        lastError: String?,
        updatedAt: Long,
    )

    @Query("DELETE FROM draft_events WHERE draft_id = :draftId")
    suspend fun deleteById(draftId: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM scheduled_reminders WHERE profile_id = :profileId")
    suspend fun getRemindersByProfile(profileId: String): List<ScheduledReminderEntity>

    @Query("SELECT * FROM scheduled_reminders")
    suspend fun getAllReminders(): List<ScheduledReminderEntity>

    @Query("SELECT * FROM scheduled_reminders WHERE todo_id = :todoId LIMIT 1")
    suspend fun getReminder(todoId: String): ScheduledReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reminder: ScheduledReminderEntity)

    @Query("DELETE FROM scheduled_reminders WHERE todo_id = :todoId")
    suspend fun deleteByTodoId(todoId: String)

    @Query("DELETE FROM scheduled_reminders WHERE profile_id = :profileId")
    suspend fun clearProfile(profileId: String)
}
