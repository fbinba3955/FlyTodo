import { common } from '@kit.AbilityKit'
import { reminderAgentManager } from '@kit.BackgroundTasksKit'
import { notificationManager } from '@kit.NotificationKit'
import { FlyTodoRdbStore } from '../database/FlyTodoRdbStore'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { TodoItem } from '../model/ApiModels'
import { AppConstants } from '../model/AppConstants'
import { HarmonyReminderRecord } from '../model/LocalModels'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { DateTimeUtil } from '../utils/DateTimeUtil'
import { Logger } from '../utils/Logger'

export class HarmonyReminderManager {
  private static instance: HarmonyReminderManager | undefined = undefined
  private syncing: boolean = false

  static getInstance(): HarmonyReminderManager {
    if (!HarmonyReminderManager.instance) {
      HarmonyReminderManager.instance = new HarmonyReminderManager()
    }
    return HarmonyReminderManager.instance
  }

  async requestNotificationPermission(context: common.UIAbilityContext): Promise<boolean> {
    try {
      const enabled = await notificationManager.isNotificationEnabled()
      if (enabled) {
        return true
      }
      await notificationManager.requestEnableNotification(context)
      return await notificationManager.isNotificationEnabled()
    } catch (err) {
      Logger.warn('HarmonyReminder', `requestEnableNotification failed: ${JSON.stringify(err)}`)
      return false
    }
  }

  async isNotificationEnabled(): Promise<boolean> {
    try {
      return await notificationManager.isNotificationEnabled()
    } catch (_) {
      return false
    }
  }

  async cancelAllForProfile(profileId: string): Promise<void> {
    const rdb = FlyTodoRdbStore.getInstance()
    const existing = await rdb.loadReminders(profileId)
    for (let i = 0; i < existing.length; i++) {
      try {
        await reminderAgentManager.cancelReminder(existing[i].reminderId)
      } catch (_) {
      }
    }
    await rdb.clearRemindersForProfile(profileId)
  }

  /**
   * 1. Runs incremental todo sync using saved server_time cursor (GET /api/v1/todos?updated_since=...)
   * 2. Fetches GET /api/v1/todos/reminders?within_hours=168
   * 3. Diffs against harmony_reminders RDB table and maintains up to 30 rolling system calendar reminders
   */
  async syncAndSchedule(profileId: string): Promise<number> {
    if (!profileId || this.syncing) {
      return 0
    }
    if (!ThemePreferenceStore.getInstance().isReminderEnabled()) {
      await this.cancelAllForProfile(profileId)
      return 0
    }

    this.syncing = true
    let scheduledCount = 0
    try {
      const api = FlyTodoApiClient.getInstance()
      const rdb = FlyTodoRdbStore.getInstance()

      // Step 1: Incremental todo sync into RDB
      const cursor = await rdb.getTodoSyncCursor(profileId)
      try {
        const deltaResp = await api.listTodos(cursor ? { updatedSince: cursor } : {})
        if (deltaResp.items && deltaResp.items.length > 0) {
          await rdb.upsertTodos(profileId, deltaResp.items)
        }
        if (deltaResp.server_time) {
          await rdb.setTodoSyncCursor(profileId, deltaResp.server_time)
        }
      } catch (err) {
        Logger.warn('HarmonyReminder', `incremental todo sync failed: ${JSON.stringify(err)}`)
      }

      // Step 2: Fetch 7-day reminder window
      const reminderTodos = await api.listTodoReminders(168)
      const nowMs = Date.now()
      const futureTodos: TodoItem[] = []
      for (let i = 0; i < reminderTodos.length; i++) {
        const item = reminderTodos[i]
        if (item.deleted_at || item.status === 'done' || item.status === 'archived') {
          continue
        }
        const targetMs = DateTimeUtil.parseIsoToMs(item.remind_at)
        if (targetMs > nowMs + 15000) {
          futureTodos.push(item)
        }
      }

      // Sort by remind_at ASC and cap at quota (30)
      futureTodos.sort((a: TodoItem, b: TodoItem): number => {
        return DateTimeUtil.parseIsoToMs(a.remind_at) - DateTimeUtil.parseIsoToMs(b.remind_at)
      })
      const windowTodos = futureTodos.slice(0, AppConstants.MAX_REMINDER_QUOTA)

      const desiredMap = new Map<string, TodoItem>()
      for (let i = 0; i < windowTodos.length; i++) {
        desiredMap.set(windowTodos[i].id, windowTodos[i])
      }

      // Step 3: Diff against existing RDB scheduled records
      const existingList = await rdb.loadReminders(profileId)
      const existingMap = new Map<string, HarmonyReminderRecord>()
      for (let i = 0; i < existingList.length; i++) {
        existingMap.set(existingList[i].todoId, existingList[i])
      }

      // Cancel reminders that are no longer valid or whose time/title changed
      for (let i = 0; i < existingList.length; i++) {
        const rec = existingList[i]
        const target = desiredMap.get(rec.todoId)
        if (!target) {
          await this.safeCancel(rec.reminderId)
          await rdb.deleteReminderRecord(profileId, rec.todoId)
        } else {
          const targetMs = DateTimeUtil.parseIsoToMs(target.remind_at)
          if (Math.abs(targetMs - rec.remindAtMs) >= 60000 || target.title !== rec.title) {
            await this.safeCancel(rec.reminderId)
            await rdb.deleteReminderRecord(profileId, rec.todoId)
            existingMap.delete(rec.todoId)
          }
        }
      }

      // Publish missing or updated reminders
      for (let i = 0; i < windowTodos.length; i++) {
        const todo = windowTodos[i]
        if (existingMap.has(todo.id)) {
          scheduledCount += 1
          continue
        }
        const remindMs = DateTimeUtil.parseIsoToMs(todo.remind_at)
        const publishedId = await this.publishCalendarReminder(todo, remindMs)
        if (publishedId >= 0) {
          await rdb.saveReminderRecord({
            todoId: todo.id,
            profileId: profileId,
            reminderId: publishedId,
            remindAtMs: remindMs,
            title: todo.title,
            eventId: todo.event_id ?? ''
          })
          scheduledCount += 1
        }
      }
      Logger.info('HarmonyReminder', `synced reminders: active=${scheduledCount}`)
    } catch (err) {
      Logger.warn('HarmonyReminder', `syncAndSchedule error: ${JSON.stringify(err)}`)
    } finally {
      this.syncing = false
    }
    return scheduledCount
  }

  private async safeCancel(reminderId: number): Promise<void> {
    try {
      await reminderAgentManager.cancelReminder(reminderId)
    } catch (_) {
    }
  }

  private async publishCalendarReminder(todo: TodoItem, remindMs: number): Promise<number> {
    const parts = DateTimeUtil.msToCalendarParts(remindMs)
    const contentText = todo.event_title && todo.event_title.length > 0
      ? `来自事件：${todo.event_title}`
      : (todo.book_name ? `事件簿：${todo.book_name}` : 'FlyTodo 待办到期提醒')

    const req: reminderAgentManager.ReminderRequestCalendar = {
      reminderType: reminderAgentManager.ReminderType.REMINDER_TYPE_CALENDAR,
      dateTime: {
        year: parts.year,
        month: parts.month,
        day: parts.day,
        hour: parts.hour,
        minute: parts.minute
      },
      title: todo.title,
      content: contentText,
      slotType: notificationManager.SlotType.SOCIAL_COMMUNICATION,
      wantAgent: {
        pkgName: 'com.flytodo.harmony',
        abilityName: 'EntryAbility'
      },
      actionButton: [
        {
          title: '标记完成',
          type: reminderAgentManager.ActionButtonType.ACTION_BUTTON_TYPE_CLOSE
        },
        {
          title: '延后 15 分钟',
          type: reminderAgentManager.ActionButtonType.ACTION_BUTTON_TYPE_SNOOZE
        }
      ],
      snoozeTimes: 3,
      timeInterval: 15 * 60
    }

    try {
      const reminderId = await reminderAgentManager.publishReminder(req)
      return reminderId
    } catch (err) {
      Logger.warn('HarmonyReminder', `publishReminder failed for todo=${todo.id}: ${JSON.stringify(err)}`)
      return -1
    }
  }
}
