package com.flytodo.android

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.flytodo.android.feature.composer.DraftUploadWorker
import com.flytodo.android.feature.todos.reminder.ReminderSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FlyTodoApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.reminderScheduler.ensureNotificationChannel()

        // 注册前后台生命周期观察：前台建立 SSE & 同步待办，退后台 30s 优雅断开 SSE
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                container.sseClient.onForeground()
                appScope.launch {
                    runCatching { container.repository.syncTodosIncrementalAndReminders() }
                    DraftUploadWorker.enqueue(this@FlyTodoApplication)
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                container.sseClient.onBackground()
            }
        })

        // 后台周期性待办增量同步与本地提醒调度
        ReminderSyncWorker.schedulePeriodic(this)

        // 启动巡检清理 >24h 孤儿草稿目录
        appScope.launch {
            runCatching { container.repository.cleanupOrphanDraftFiles() }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return container.imageLoader
    }
}
