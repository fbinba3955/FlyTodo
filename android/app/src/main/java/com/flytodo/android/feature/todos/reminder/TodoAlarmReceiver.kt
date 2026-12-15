package com.flytodo.android.feature.todos.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.flytodo.android.MainActivity
import com.flytodo.android.R

class TodoAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val todoId = intent.getStringExtra(TodoReminderScheduler.EXTRA_TODO_ID) ?: return
        val profileId = intent.getStringExtra(TodoReminderScheduler.EXTRA_PROFILE_ID).orEmpty()
        val title = intent.getStringExtra(TodoReminderScheduler.EXTRA_TITLE) ?: "待办到期提醒"
        val eventId = intent.getStringExtra(TodoReminderScheduler.EXTRA_EVENT_ID)
        val eventTitle = intent.getStringExtra(TodoReminderScheduler.EXTRA_EVENT_TITLE)

        val notifId = TodoReminderScheduler.requestCodeFor(todoId)

        val openIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("flytodo://todo/$todoId"),
            context,
            MainActivity::class.java,
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val doneIntent = Intent(context, TodoNotificationActionReceiver::class.java).apply {
            action = TodoNotificationActionReceiver.ACTION_MARK_DONE
            putExtra(TodoReminderScheduler.EXTRA_TODO_ID, todoId)
            putExtra(TodoReminderScheduler.EXTRA_PROFILE_ID, profileId)
            putExtra(TodoNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
        }
        val donePi = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(context, TodoNotificationActionReceiver::class.java).apply {
            action = TodoNotificationActionReceiver.ACTION_SNOOZE_15M
            putExtra(TodoReminderScheduler.EXTRA_TODO_ID, todoId)
            putExtra(TodoReminderScheduler.EXTRA_PROFILE_ID, profileId)
            putExtra(TodoReminderScheduler.EXTRA_TITLE, title)
            putExtra(TodoReminderScheduler.EXTRA_EVENT_ID, eventId)
            putExtra(TodoReminderScheduler.EXTRA_EVENT_TITLE, eventTitle)
            putExtra(TodoNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val subtitle = if (!eventTitle.isNullOrBlank()) {
            "来自事件：$eventTitle"
        } else {
            "FlyTodo 待办提醒"
        }

        val builder = NotificationCompat.Builder(context, TodoReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "✓ 标记完成", donePi)
            .addAction(0, "延后 15 分钟", snoozePi)

        if (!eventId.isNullOrBlank()) {
            val openEventIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("flytodo://event/$eventId"),
                context,
                MainActivity::class.java,
            )
            val eventPi = PendingIntent.getActivity(
                context,
                notifId + 3,
                openEventIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "查看原事件", eventPi)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        }
    }
}
