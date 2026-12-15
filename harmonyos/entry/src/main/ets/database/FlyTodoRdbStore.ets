import { common } from '@kit.AbilityKit'
import { relationalStore } from '@kit.ArkData'
import { EventBookItem, EventItem, TodoItem } from '../model/ApiModels'
import { DraftAttachment, DraftEvent, DraftStatus, HarmonyReminderRecord } from '../model/LocalModels'
import { Logger } from '../utils/Logger'

const DB_NAME: string = 'flytodo_v1.db'

const CREATE_CACHED_BOOKS_SQL: string = `
CREATE TABLE IF NOT EXISTS cached_books (
  book_id TEXT NOT NULL,
  profile_id TEXT NOT NULL,
  sort_order INTEGER DEFAULT 0,
  is_default INTEGER DEFAULT 0,
  payload_json TEXT NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (book_id, profile_id)
)`

const CREATE_CACHED_EVENTS_SQL: string = `
CREATE TABLE IF NOT EXISTS cached_events (
  event_id TEXT NOT NULL,
  profile_id TEXT NOT NULL,
  book_id TEXT NOT NULL,
  entry_type TEXT NOT NULL DEFAULT 'event',
  is_archived INTEGER DEFAULT 0,
  created_at TEXT NOT NULL,
  payload_json TEXT NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (event_id, profile_id)
)`

const CREATE_CACHED_TODOS_SQL: string = `
CREATE TABLE IF NOT EXISTS cached_todos (
  todo_id TEXT NOT NULL,
  profile_id TEXT NOT NULL,
  book_id TEXT NOT NULL,
  status TEXT NOT NULL,
  due_at TEXT,
  payload_json TEXT NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (todo_id, profile_id)
)`

const CREATE_DRAFT_EVENTS_SQL: string = `
CREATE TABLE IF NOT EXISTS draft_events (
  draft_id TEXT PRIMARY KEY,
  profile_id TEXT NOT NULL,
  client_request_id TEXT UNIQUE NOT NULL,
  book_id TEXT,
  title TEXT,
  note TEXT,
  save_mode TEXT,
  entry_type TEXT DEFAULT 'event',
  provider_id TEXT,
  tag_ids_json TEXT,
  new_tags_json TEXT,
  source TEXT,
  attachments_json TEXT,
  status TEXT NOT NULL,
  retry_count INTEGER DEFAULT 0,
  last_error TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
)`

const CREATE_HARMONY_REMINDERS_SQL: string = `
CREATE TABLE IF NOT EXISTS harmony_reminders (
  todo_id TEXT NOT NULL,
  profile_id TEXT NOT NULL,
  reminder_id INTEGER NOT NULL,
  remind_at_ms INTEGER NOT NULL,
  title TEXT NOT NULL,
  event_id TEXT,
  PRIMARY KEY (todo_id, profile_id)
)`

const CREATE_SYNC_CURSORS_SQL: string = `
CREATE TABLE IF NOT EXISTS sync_cursors (
  profile_id TEXT PRIMARY KEY,
  todo_cursor TEXT NOT NULL,
  updated_at INTEGER NOT NULL
)`

export class FlyTodoRdbStore {
  private static instance: FlyTodoRdbStore | undefined = undefined
  private store: relationalStore.RdbStore | undefined = undefined
  private initPromise: Promise<void> | undefined = undefined

  static getInstance(): FlyTodoRdbStore {
    if (!FlyTodoRdbStore.instance) {
      FlyTodoRdbStore.instance = new FlyTodoRdbStore()
    }
    return FlyTodoRdbStore.instance
  }

  async init(context: common.Context): Promise<void> {
    if (this.store) {
      return
    }
    if (this.initPromise) {
      await this.initPromise
      return
    }
    this.initPromise = this.openAndMigrate(context)
    await this.initPromise
  }

  private async openAndMigrate(context: common.Context): Promise<void> {
    try {
      const config: relationalStore.StoreConfig = {
        name: DB_NAME,
        securityLevel: relationalStore.SecurityLevel.S1
      }
      const rdb = await relationalStore.getRdbStore(context, config)
      await rdb.executeSql(CREATE_CACHED_BOOKS_SQL)
      await rdb.executeSql(CREATE_CACHED_EVENTS_SQL)
      await rdb.executeSql(CREATE_CACHED_TODOS_SQL)
      await rdb.executeSql(CREATE_DRAFT_EVENTS_SQL)
      await rdb.executeSql(CREATE_HARMONY_REMINDERS_SQL)
      await rdb.executeSql(CREATE_SYNC_CURSORS_SQL)
      // Safe schema migrations for existing installs
      try {
        await rdb.executeSql("ALTER TABLE cached_events ADD COLUMN entry_type TEXT NOT NULL DEFAULT 'event'")
      } catch (_) {
      }
      try {
        await rdb.executeSql("ALTER TABLE draft_events ADD COLUMN entry_type TEXT DEFAULT 'event'")
      } catch (_) {
      }
      this.store = rdb
      Logger.info('FlyTodoRdb', 'RDB store initialized')
    } catch (err) {
      Logger.error('FlyTodoRdb', `RDB init failed: ${JSON.stringify(err)}`)
      this.initPromise = undefined
    }
  }

  // -------------------- Cached Books --------------------

  async replaceBooks(profileId: string, books: EventBookItem[]): Promise<void> {
    if (!this.store || !profileId) {
      return
    }
    try {
      const pred = new relationalStore.RdbPredicates('cached_books')
      pred.equalTo('profile_id', profileId)
      await this.store.delete(pred)
      const now = Date.now()
      for (let i = 0; i < books.length; i++) {
        const b = books[i]
        const bucket: relationalStore.ValuesBucket = {
          book_id: b.id,
          profile_id: profileId,
          sort_order: b.sort_order,
          is_default: b.is_default ? 1 : 0,
          payload_json: JSON.stringify(b),
          updated_at: now
        }
        await this.store.insert('cached_books', bucket)
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `replaceBooks failed: ${JSON.stringify(err)}`)
    }
  }

  async loadBooks(profileId: string): Promise<EventBookItem[]> {
    if (!this.store || !profileId) {
      return []
    }
    const result: EventBookItem[] = []
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('cached_books')
      pred.equalTo('profile_id', profileId)
      pred.orderByDesc('is_default')
      pred.orderByAsc('sort_order')
      rs = await this.store.query(pred, ['payload_json'])
      while (rs.goToNextRow()) {
        const json = rs.getString(0)
        if (json) {
          result.push(JSON.parse(json) as EventBookItem)
        }
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `loadBooks failed: ${JSON.stringify(err)}`)
    } finally {
      rs?.close()
    }
    return result
  }

  // -------------------- Cached Events --------------------

  async replaceBookEvents(
    profileId: string,
    bookId: string,
    isArchived: boolean,
    events: EventItem[],
    entryType: string = 'event'
  ): Promise<void> {
    if (!this.store || !profileId) {
      return
    }
    try {
      const pred = new relationalStore.RdbPredicates('cached_events')
      pred.equalTo('profile_id', profileId)
      if (bookId) {
        pred.equalTo('book_id', bookId)
      }
      pred.equalTo('entry_type', entryType)
      if (entryType !== 'note') {
        pred.equalTo('is_archived', isArchived ? 1 : 0)
      }
      await this.store.delete(pred)
      const now = Date.now()
      for (let i = 0; i < events.length; i++) {
        const ev = events[i]
        const bucket: relationalStore.ValuesBucket = {
          event_id: ev.id,
          profile_id: profileId,
          book_id: ev.book_id,
          entry_type: ev.entry_type || entryType,
          is_archived: ev.is_archived ? 1 : 0,
          created_at: ev.created_at,
          payload_json: JSON.stringify(ev),
          updated_at: now
        }
        await this.store.insert('cached_events', bucket)
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `replaceBookEvents failed: ${JSON.stringify(err)}`)
    }
  }

  async loadBookEvents(
    profileId: string,
    bookId: string,
    isArchived: boolean,
    entryType: string = 'event'
  ): Promise<EventItem[]> {
    if (!this.store || !profileId) {
      return []
    }
    const result: EventItem[] = []
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('cached_events')
      pred.equalTo('profile_id', profileId)
      if (bookId) {
        pred.equalTo('book_id', bookId)
      }
      pred.equalTo('entry_type', entryType)
      if (entryType !== 'note') {
        pred.equalTo('is_archived', isArchived ? 1 : 0)
      }
      pred.orderByDesc('created_at')
      rs = await this.store.query(pred, ['payload_json'])
      while (rs.goToNextRow()) {
        const json = rs.getString(0)
        if (json) {
          result.push(JSON.parse(json) as EventItem)
        }
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `loadBookEvents failed: ${JSON.stringify(err)}`)
    } finally {
      rs?.close()
    }
    return result
  }

  // -------------------- Cached Todos --------------------

  async upsertTodos(profileId: string, todos: TodoItem[]): Promise<void> {
    if (!this.store || !profileId) {
      return
    }
    const now = Date.now()
    for (let i = 0; i < todos.length; i++) {
      const todo = todos[i]
      try {
        const delPred = new relationalStore.RdbPredicates('cached_todos')
        delPred.equalTo('todo_id', todo.id)
        delPred.equalTo('profile_id', profileId)
        await this.store.delete(delPred)
        if (!todo.deleted_at) {
          const bucket: relationalStore.ValuesBucket = {
            todo_id: todo.id,
            profile_id: profileId,
            book_id: todo.book_id,
            status: todo.status,
            due_at: todo.due_at ?? '',
            payload_json: JSON.stringify(todo),
            updated_at: now
          }
          await this.store.insert('cached_todos', bucket)
        }
      } catch (err) {
        Logger.warn('FlyTodoRdb', `upsertTodo failed: ${JSON.stringify(err)}`)
      }
    }
  }

  async loadCachedTodos(profileId: string): Promise<TodoItem[]> {
    if (!this.store || !profileId) {
      return []
    }
    const result: TodoItem[] = []
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('cached_todos')
      pred.equalTo('profile_id', profileId)
      rs = await this.store.query(pred, ['payload_json'])
      while (rs.goToNextRow()) {
        const json = rs.getString(0)
        if (json) {
          result.push(JSON.parse(json) as TodoItem)
        }
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `loadCachedTodos failed: ${JSON.stringify(err)}`)
    } finally {
      rs?.close()
    }
    return result
  }

  // -------------------- Draft Events --------------------

  async saveDraft(draft: DraftEvent): Promise<void> {
    if (!this.store) {
      return
    }
    try {
      const delPred = new relationalStore.RdbPredicates('draft_events')
      delPred.equalTo('draft_id', draft.draftId)
      await this.store.delete(delPred)

      const bucket: relationalStore.ValuesBucket = {
        draft_id: draft.draftId,
        profile_id: draft.profileId,
        client_request_id: draft.clientRequestId,
        book_id: draft.bookId,
        title: draft.title,
        note: draft.note,
        save_mode: draft.saveMode,
        entry_type: draft.entryType || 'event',
        provider_id: draft.providerId,
        tag_ids_json: JSON.stringify(draft.tagIds),
        new_tags_json: JSON.stringify(draft.newTags),
        source: draft.source,
        attachments_json: JSON.stringify(draft.attachments),
        status: draft.status,
        retry_count: draft.retryCount,
        last_error: draft.lastError,
        created_at: draft.createdAt,
        updated_at: draft.updatedAt
      }
      await this.store.insert('draft_events', bucket)
    } catch (err) {
      Logger.error('FlyTodoRdb', `saveDraft failed: ${JSON.stringify(err)}`)
    }
  }

  async updateDraftStatus(draftId: string, status: string, retryCount: number, lastError: string): Promise<void> {
    if (!this.store) {
      return
    }
    try {
      const pred = new relationalStore.RdbPredicates('draft_events')
      pred.equalTo('draft_id', draftId)
      const bucket: relationalStore.ValuesBucket = {
        status: status,
        retry_count: retryCount,
        last_error: lastError,
        updated_at: Date.now()
      }
      await this.store.update(bucket, pred)
    } catch (err) {
      Logger.warn('FlyTodoRdb', `updateDraftStatus failed: ${JSON.stringify(err)}`)
    }
  }

  async deleteDraft(draftId: string): Promise<void> {
    if (!this.store) {
      return
    }
    try {
      const pred = new relationalStore.RdbPredicates('draft_events')
      pred.equalTo('draft_id', draftId)
      await this.store.delete(pred)
    } catch (err) {
      Logger.warn('FlyTodoRdb', `deleteDraft failed: ${JSON.stringify(err)}`)
    }
  }

  private rowToDraft(rs: relationalStore.ResultSet): DraftEvent {
    const tagIdsRaw = rs.getString(rs.getColumnIndex('tag_ids_json'))
    const newTagsRaw = rs.getString(rs.getColumnIndex('new_tags_json'))
    const attachRaw = rs.getString(rs.getColumnIndex('attachments_json'))
    let tagIds: string[] = []
    let newTags: string[] = []
    let attachments: DraftAttachment[] = []
    try {
      tagIds = JSON.parse(tagIdsRaw || '[]') as string[]
    } catch (_) {
      tagIds = []
    }
    try {
      newTags = JSON.parse(newTagsRaw || '[]') as string[]
    } catch (_) {
      newTags = []
    }
    try {
      attachments = JSON.parse(attachRaw || '[]') as DraftAttachment[]
    } catch (_) {
      attachments = []
    }
    let entryType = 'event'
    try {
      const etIdx = rs.getColumnIndex('entry_type')
      if (etIdx >= 0) {
        entryType = rs.getString(etIdx) || 'event'
      }
    } catch (_) {
      entryType = 'event'
    }
    return {
      draftId: rs.getString(rs.getColumnIndex('draft_id')),
      profileId: rs.getString(rs.getColumnIndex('profile_id')),
      clientRequestId: rs.getString(rs.getColumnIndex('client_request_id')),
      bookId: rs.getString(rs.getColumnIndex('book_id')),
      title: rs.getString(rs.getColumnIndex('title')),
      note: rs.getString(rs.getColumnIndex('note')),
      saveMode: rs.getString(rs.getColumnIndex('save_mode')),
      entryType: entryType,
      providerId: rs.getString(rs.getColumnIndex('provider_id')),
      tagIds: tagIds,
      newTags: newTags,
      source: rs.getString(rs.getColumnIndex('source')),
      attachments: attachments,
      status: rs.getString(rs.getColumnIndex('status')),
      retryCount: rs.getLong(rs.getColumnIndex('retry_count')),
      lastError: rs.getString(rs.getColumnIndex('last_error')),
      createdAt: rs.getLong(rs.getColumnIndex('created_at')),
      updatedAt: rs.getLong(rs.getColumnIndex('updated_at'))
    }
  }

  async loadDrafts(profileId: string): Promise<DraftEvent[]> {
    if (!this.store || !profileId) {
      return []
    }
    const list: DraftEvent[] = []
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('draft_events')
      pred.equalTo('profile_id', profileId)
      pred.orderByDesc('created_at')
      rs = await this.store.query(pred)
      while (rs.goToNextRow()) {
        const draft = this.rowToDraft(rs)
        if (draft.status !== DraftStatus.SYNCED) {
          list.push(draft)
        }
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `loadDrafts failed: ${JSON.stringify(err)}`)
    } finally {
      rs?.close()
    }
    return list
  }

  async getDraftById(draftId: string): Promise<DraftEvent | undefined> {
    if (!this.store || !draftId) {
      return undefined
    }
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('draft_events')
      pred.equalTo('draft_id', draftId)
      rs = await this.store.query(pred)
      if (rs.goToFirstRow()) {
        return this.rowToDraft(rs)
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `getDraftById failed: ${JSON.stringify(err)}`)
    } finally {
      rs?.close()
    }
    return undefined
  }

  async loadAllDraftIds(): Promise<Set<string>> {
    const ids = new Set<string>()
    if (!this.store) {
      return ids
    }
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('draft_events')
      rs = await this.store.query(pred, ['draft_id'])
      while (rs.goToNextRow()) {
        ids.add(rs.getString(0))
      }
    } catch (_) {
    } finally {
      rs?.close()
    }
    return ids
  }

  async loadPendingUploadDrafts(profileId: string): Promise<DraftEvent[]> {
    const all = await this.loadDrafts(profileId)
    const pending: DraftEvent[] = []
    for (let i = all.length - 1; i >= 0; i--) {
      const st = all[i].status
      if (st === DraftStatus.QUEUED || st === DraftStatus.FAILED_RETRYABLE) {
        pending.push(all[i])
      }
    }
    return pending
  }

  // -------------------- Harmony Reminders --------------------

  async loadReminders(profileId: string): Promise<HarmonyReminderRecord[]> {
    if (!this.store || !profileId) {
      return []
    }
    const list: HarmonyReminderRecord[] = []
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('harmony_reminders')
      pred.equalTo('profile_id', profileId)
      rs = await this.store.query(pred)
      while (rs.goToNextRow()) {
        list.push({
          todoId: rs.getString(rs.getColumnIndex('todo_id')),
          profileId: rs.getString(rs.getColumnIndex('profile_id')),
          reminderId: rs.getLong(rs.getColumnIndex('reminder_id')),
          remindAtMs: rs.getLong(rs.getColumnIndex('remind_at_ms')),
          title: rs.getString(rs.getColumnIndex('title')),
          eventId: rs.getString(rs.getColumnIndex('event_id'))
        })
      }
    } catch (err) {
      Logger.warn('FlyTodoRdb', `loadReminders failed: ${JSON.stringify(err)}`)
    } finally {
      rs?.close()
    }
    return list
  }

  async saveReminderRecord(record: HarmonyReminderRecord): Promise<void> {
    if (!this.store) {
      return
    }
    try {
      const delPred = new relationalStore.RdbPredicates('harmony_reminders')
      delPred.equalTo('todo_id', record.todoId)
      delPred.equalTo('profile_id', record.profileId)
      await this.store.delete(delPred)
      const bucket: relationalStore.ValuesBucket = {
        todo_id: record.todoId,
        profile_id: record.profileId,
        reminder_id: record.reminderId,
        remind_at_ms: record.remindAtMs,
        title: record.title,
        event_id: record.eventId
      }
      await this.store.insert('harmony_reminders', bucket)
    } catch (err) {
      Logger.warn('FlyTodoRdb', `saveReminderRecord failed: ${JSON.stringify(err)}`)
    }
  }

  async deleteReminderRecord(profileId: string, todoId: string): Promise<void> {
    if (!this.store) {
      return
    }
    try {
      const pred = new relationalStore.RdbPredicates('harmony_reminders')
      pred.equalTo('profile_id', profileId)
      pred.equalTo('todo_id', todoId)
      await this.store.delete(pred)
    } catch (_) {
    }
  }

  async clearRemindersForProfile(profileId: string): Promise<void> {
    if (!this.store) {
      return
    }
    try {
      const pred = new relationalStore.RdbPredicates('harmony_reminders')
      pred.equalTo('profile_id', profileId)
      await this.store.delete(pred)
    } catch (_) {
    }
  }

  // -------------------- Sync Cursors --------------------

  async getTodoSyncCursor(profileId: string): Promise<string> {
    if (!this.store || !profileId) {
      return ''
    }
    let rs: relationalStore.ResultSet | undefined = undefined
    try {
      const pred = new relationalStore.RdbPredicates('sync_cursors')
      pred.equalTo('profile_id', profileId)
      rs = await this.store.query(pred, ['todo_cursor'])
      if (rs.goToFirstRow()) {
        return rs.getString(0) || ''
      }
    } catch (_) {
    } finally {
      rs?.close()
    }
    return ''
  }

  async setTodoSyncCursor(profileId: string, cursorIso: string): Promise<void> {
    if (!this.store || !profileId || !cursorIso) {
      return
    }
    try {
      const delPred = new relationalStore.RdbPredicates('sync_cursors')
      delPred.equalTo('profile_id', profileId)
      await this.store.delete(delPred)
      const bucket: relationalStore.ValuesBucket = {
        profile_id: profileId,
        todo_cursor: cursorIso,
        updated_at: Date.now()
      }
      await this.store.insert('sync_cursors', bucket)
    } catch (_) {
    }
  }
}
