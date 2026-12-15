package com.flytodo.android.feature.todos.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.flytodo.android.MainActivity
import com.flytodo.android.R
import com.flytodo.android.core.database.ReminderDao
import com.flytodo.android.core.database.ScheduledReminderEntity
import com.flytodo.android.core.model.TodoItem
import com.flytodo.android.core.util.DateTimeUtils
import kotlin.math.abs

/**
 * 原生本地待办到期提醒调度器（对齐设计文档 3.6 & 5.3 节）：
 * - 基于 scheduled_reminders Room 表进行 Diff（新增/改期/取消）；
 * - Android 12+ 自动检查 canScheduleExactAlarms()，未授权时优雅降级为 setAndAllowWhileIdle；
 * - 30 分钟内刚错过的提醒合并展示一条汇总通知，不轰炸通知栏。
 */
class TodoReminderScheduler(
    private val context: Context,
    private val reminderDao: ReminderDao,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun ensureNotificationChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "待办到期提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "FlyTodo 本地精准待办提醒通知"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    suspend fun syncReminders(
        profileId: String,
        todos: List<TodoItem>,
        remindersEnabled: Boolean,
    ) {
        ensureNotificationChannel()
        val existing = reminderDao.getRemindersByProfile(profileId).associateBy { it.todoId }

        if (!remindersEnabled) {
            existing.values.forEach { cancelAlarm(it) }
            reminderDao.clearProfile(profileId)
            return
        }

        val nowMs = System.currentTimeMillis()
        val missedWindowMs = 30L * 60L * 1000L
        val validFuture = mutableMapOf<String, ScheduledReminderEntity>()
        val recentlyMissed = mutableListOf<TodoItem>()

        todos.forEach { todo ->
            val remindMs = DateTimeUtils.toEpochMs(todo.remindAt) ?: return@forEach
            val active = todo.deletedAt == null && (todo.status == "pending" || todo.status == "in_progress")
            if (!active) return@forEach

            if (remindMs > nowMs) {
                validFuture[todo.id] = ScheduledReminderEntity(
                    todoId = todo.id,
                    profileId = profileId,
                    requestCode = requestCodeFor(todo.id),
                    triggerAtMs = remindMs,
                    title = todo.title,
                    eventId = todo.eventId,
                    eventTitle = todo.eventTitle,
                )
            } else if (nowMs - remindMs in 1..missedWindowMs && existing[todo.id] == null) {
                recentlyMissed.add(todo)
            }
        }

        // 取消已完成/已删除/取消提醒的闹钟
        existing.forEach { (todoId, oldEntity) ->
            val next = validFuture[todoId]
            if (next == null) {
                cancelAlarm(oldEntity)
                reminderDao.deleteByTodoId(todoId)
            } else if (next.triggerAtMs != oldEntity.triggerAtMs || next.title != oldEntity.title) {
                scheduleAlarm(next)
                reminderDao.upsert(next)
            }
        }

        // 新增提醒
        validFuture.forEach { (todoId, entity) ->
            if (!existing.containsKey(todoId)) {
                scheduleAlarm(entity)
                reminderDao.upsert(entity)
            }
        }

        // 对 30 分钟内刚错过的提醒展示合并汇总通知
        if (recentlyMissed.isNotEmpty()) {
            showMissedSummaryNotification(recentlyMissed)
        }
    }

    suspend fun cancelAllForProfile(profileId: String) {
        val list = reminderDao.getRemindersByProfile(profileId)
        list.forEach { cancelAlarm(it) }
        reminderDao.clearProfile(profileId)
    }

    suspend fun cancelForTodo(todoId: String) {
        val entity = reminderDao.getReminder(todoId) ?: return
        cancelAlarm(entity)
        reminderDao.deleteByTodoId(todoId)
    }

    suspend fun scheduleSingle(
        profileId: String,
        todoId: String,
        title: String,
        triggerAtMs: Long,
        eventId: String?,
        eventTitle: String?,
    ) {
        ensureNotificationChannel()
        val entity = ScheduledReminderEntity(
            todoId = todoId,
            profileId = profileId,
            requestCode = requestCodeFor(todoId),
            triggerAtMs = triggerAtMs,
            title = title,
            eventId = eventId,
            eventTitle = eventTitle,
        )
        scheduleAlarm(entity)
        reminderDao.upsert(entity)
    }

    suspend fun rescheduleAllAfterBoot() {
        ensureNotificationChannel()
        val nowMs = System.currentTimeMillis()
        val all = reminderDao.getAllReminders()
        val missed = mutableListOf<ScheduledReminderEntity>()
        all.forEach { entity ->
            if (entity.triggerAtMs > nowMs) {
                scheduleAlarm(entity)
            } else {
                if (nowMs - entity.triggerAtMs <= 30L * 60L * 1000L) {
                    missed.add(entity)
                }
                reminderDao.deleteByTodoId(entity.todoId)
            }
        }
        if (missed.isNotEmpty()) {
            showMissedEntitySummary(missed)
        }
    }

    private fun scheduleAlarm(entity: ScheduledReminderEntity) {
        val pi = buildAlarmPendingIntent(entity)
        runCatching {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entity.triggerAtMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entity.triggerAtMs, pi)
            }
        }
    }

    private fun cancelAlarm(entity: ScheduledReminderEntity) {
        val pi = buildAlarmPendingIntent(entity)
        alarmManager.cancel(pi)
        pi.cancel()
    }

    private fun buildAlarmPendingIntent(entity: ScheduledReminderEntity): PendingIntent {
        val intent = Intent(context, TodoAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TODO_ID, entity.todoId)
            putExtra(EXTRA_PROFILE_ID, entity.profileId)
            putExtra(EXTRA_TITLE, entity.title)
            putExtra(EXTRA_EVENT_ID, entity.eventId)
            putExtra(EXTRA_EVENT_TITLE, entity.eventTitle)
        }
        return PendingIntent.getBroadcast(
            context,
            entity.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun showMissedSummaryNotification(missed: List<TodoItem>) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("flytodo://todo/${missed.first().id}"), context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentText = if (missed.size == 1) {
            missed.first().title
        } else {
            missed.take(3).joinToString(" · ") { it.title }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("您有 ${missed.size} 条待办提醒已到达")
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, notification)
        }
    }

    private fun showMissedEntitySummary(missed: List<ScheduledReminderEntity>) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("flytodo://todo/${missed.first().todoId}"), context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("您有 ${missed.size} 条待办提醒已到达")
            .setContentText(missed.take(3).joinToString(" · ") { it.title })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "flytodo_todo_reminders"
        const val EXTRA_TODO_ID = "extra_todo_id"
        const val EXTRA_PROFILE_ID = "extra_profile_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_EVENT_ID = "extra_event_id"
        const val EXTRA_EVENT_TITLE = "extra_event_title"
        private const val SUMMARY_NOTIFICATION_ID = 900_001

        fun requestCodeFor(todoId: String): Int = abs(todoId.hashCode()) % 500_000 + 10_000
    }
}
