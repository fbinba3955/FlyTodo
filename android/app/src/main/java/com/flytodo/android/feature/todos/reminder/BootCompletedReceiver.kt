package com.flytodo.android.feature.todos.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flytodo.android.FlyTodoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 监听 BOOT_COMPLETED / TIME_SET / TIMEZONE_CHANGED，系统重启或改时区后自动重建全部未来闹钟。
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }
        val app = context.applicationContext as? FlyTodoApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reminderScheduler.rescheduleAllAfterBoot()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
