package com.flytodo.android.feature.todos.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.flytodo.android.FlyTodoApplication
import com.flytodo.android.core.model.TodoUpdateRequest
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant

class TodoNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val todoId = intent.getStringExtra(TodoReminderScheduler.EXTRA_TODO_ID) ?: return
        val profileId = intent.getStringExtra(TodoReminderScheduler.EXTRA_PROFILE_ID).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId > 0) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }

        val app = context.applicationContext as? FlyTodoApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_MARK_DONE -> {
                        app.container.reminderScheduler.cancelForTodo(todoId)
                        runCatching {
                            app.container.repository.updateTodo(
                                todoId = todoId,
                                request = TodoUpdateRequest(status = "done"),
                            )
                        }
                    }
                    ACTION_SNOOZE_15M -> {
                        val nextInstant = Instant.now().plusSeconds(15L * 60L)
                        val title = intent.getStringExtra(TodoReminderScheduler.EXTRA_TITLE) ?: "待办到期提醒"
                        val eventId = intent.getStringExtra(TodoReminderScheduler.EXTRA_EVENT_ID)
                        val eventTitle = intent.getStringExtra(TodoReminderScheduler.EXTRA_EVENT_TITLE)
                        if (profileId.isNotBlank()) {
                            app.container.reminderScheduler.scheduleSingle(
                                profileId = profileId,
                                todoId = todoId,
                                title = title,
                                triggerAtMs = nextInstant.toEpochMilli(),
                                eventId = eventId,
                                eventTitle = eventTitle,
                            )
                        }
                        runCatching {
                            app.container.repository.updateTodo(
                                todoId = todoId,
                                request = TodoUpdateRequest(remindAt = DateTimeUtils.toIsoUtc(nextInstant)),
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_DONE = "com.flytodo.android.ACTION_TODO_MARK_DONE"
        const val ACTION_SNOOZE_15M = "com.flytodo.android.ACTION_TODO_SNOOZE_15M"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
