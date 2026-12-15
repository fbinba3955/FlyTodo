import { common } from '@kit.AbilityKit'
import { connection } from '@kit.NetworkKit'
import { AssetTokenStore } from '../database/AssetTokenStore'
import { FlyTodoRdbStore } from '../database/FlyTodoRdbStore'
import { ServerProfileStore } from '../database/ServerProfileStore'
import { ThemePreferenceStore } from '../designsystem/ThemePreferenceStore'
import { AudioPlaybackService } from '../media/AudioPlaybackService'
import { SandboxFileManager } from '../media/SandboxFileManager'
import {
  EventBookItem,
  EventImageItem,
  EventItem,
  LlmProviderOption,
  SseEventPayload,
  SystemInfoResponse,
  TagItem,
  TodoItem
} from '../model/ApiModels'
import { DraftEvent, ImageLightboxState, ServerProfile } from '../model/LocalModels'
import { EventSseClient } from '../network/EventSseClient'
import { FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { MediaUrlHelper } from '../network/MediaUrlHelper'
import { Logger } from '../utils/Logger'
import { DraftUploadScheduler } from './DraftUploadScheduler'
import { HarmonyReminderManager } from './HarmonyReminderManager'

export type AppStage = 'splash' | 'server_connect' | 'auth' | 'main'

@ObservedV2
export class AppStateStore {
  private static instance: AppStateStore | undefined = undefined

  @Trace appStage: AppStage = 'splash'
  @Trace activeProfile: ServerProfile | undefined = undefined
  @Trace profiles: ServerProfile[] = []
  @Trace systemInfo: SystemInfoResponse | undefined = undefined
  @Trace llmOptions: LlmProviderOption[] = []

  @Trace books: EventBookItem[] = []
  @Trace activeBookId: string = ''
  @Trace bookTags: TagItem[] = []
  @Trace selectedTagIds: string[] = []
  @Trace archivedMode: string = 'active' // 'active' | 'archived' | 'note'
  @Trace eventSearchQuery: string = ''
  @Trace events: EventItem[] = []
  @Trace eventsLoading: boolean = false

  @Trace notes: EventItem[] = []
  @Trace notesLoading: boolean = false
  @Trace notesBookFilterId: string = ''
  @Trace notesTags: TagItem[] = []
  @Trace notesSelectedTagIds: string[] = []
  @Trace notesSearchQuery: string = ''

  @Trace todoView: string = 'all' // 'all' | 'today' | 'upcoming' | 'overdue' | 'completed'
  @Trace todoBookFilterId: string = ''
  @Trace todoSearchQuery: string = ''
  @Trace todos: TodoItem[] = []
  @Trace todosLoading: boolean = false
  @Trace overdueCount: number = 0

  @Trace drafts: DraftEvent[] = []
  @Trace pendingDraftCount: number = 0
  @Trace scheduledReminderCount: number = 0
  @Trace toastMessage: string = ''
  @Trace toastSeq: number = 0
  @Trace sessionExpiredNotice: string = ''

  @Trace lightboxVisible: boolean = false
  @Trace lightboxImages: EventImageItem[] = []
  @Trace lightboxLocalPaths: string[] = []
  @Trace lightboxIndex: number = 0

  @Trace dataVersion: number = 0

  private initialized: boolean = false
  private netCon: connection.NetConnection | undefined = undefined

  static getInstance(): AppStateStore {
    if (!AppStateStore.instance) {
      AppStateStore.instance = new AppStateStore()
    }
    return AppStateStore.instance
  }

  showToast(msg: string): void {
    this.toastMessage = msg
    this.toastSeq += 1
  }

  openImageLightbox(images: EventImageItem[], index: number): void {
    this.lightboxImages = images.slice()
    this.lightboxLocalPaths = []
    this.lightboxIndex = Math.max(0, Math.min(index, Math.max(0, images.length - 1)))
    this.lightboxVisible = true
  }

  openLocalImageLightbox(localPaths: string[], index: number): void {
    this.lightboxImages = []
    this.lightboxLocalPaths = localPaths.slice()
    this.lightboxIndex = Math.max(0, Math.min(index, Math.max(0, localPaths.length - 1)))
    this.lightboxVisible = true
  }

  closeImageLightbox(): void {
    this.lightboxVisible = false
  }

  getLightboxState(): ImageLightboxState {
    return {
      visible: this.lightboxVisible,
      images: this.lightboxImages,
      localPaths: this.lightboxLocalPaths,
      initialIndex: this.lightboxIndex
    }
  }

  getActiveBook(): EventBookItem | undefined {
    for (let i = 0; i < this.books.length; i++) {
      if (this.books[i].id === this.activeBookId) {
        return this.books[i]
      }
    }
    return this.books.length > 0 ? this.books[0] : undefined
  }

  async bootstrap(context: common.Context): Promise<void> {
    if (this.initialized) {
      return
    }
    this.initialized = true

    ThemePreferenceStore.getInstance().init(context)
    ThemePreferenceStore.getInstance().applyColorMode(context)
    AssetTokenStore.getInstance().init(context)
    ServerProfileStore.getInstance().init(context)
    SandboxFileManager.init(context)
    MediaUrlHelper.init(context)
    await FlyTodoRdbStore.getInstance().init(context)

    // Sweep orphan draft directories older than 24h
    const draftIds = await FlyTodoRdbStore.getInstance().loadAllDraftIds()
    SandboxFileManager.sweepOrphanDraftDirs(draftIds)

    FlyTodoApiClient.getInstance().setUnauthorizedHandler((): void => {
      void this.handleUnauthorized()
    })

    DraftUploadScheduler.getInstance().setCallbacks({
      onDraftsChanged: (): void => {
        void this.reloadDrafts()
      },
      onEventUploaded: (ev: EventItem): void => {
        this.upsertEventInList(ev)
        void this.refreshBooks()
        void this.refreshTodos()
        this.showToast(ev.entry_type === 'note' ? '笔记已同步至服务器' : '事件已同步至服务器')
      }
    })

    EventSseClient.getInstance().addListener((eventName: string, payload: SseEventPayload): void => {
      this.handleSseMessage(eventName, payload)
    })

    this.registerNetworkListener()
    await this.restoreActiveSession()
  }

  private registerNetworkListener(): void {
    try {
      const nc = connection.createNetConnection()
      this.netCon = nc
      nc.register((): void => {})
      nc.on('netAvailable', (): void => {
        const profile = this.activeProfile
        if (profile && this.appStage === 'main') {
          void DraftUploadScheduler.getInstance().processQueue(profile.profileId)
          EventSseClient.getInstance().onForeground()
        }
      })
    } catch (err) {
      Logger.debug('AppState', `network listener skipped: ${JSON.stringify(err)}`)
    }
  }

  async restoreActiveSession(): Promise<void> {
    const store = ServerProfileStore.getInstance()
    this.profiles = store.getAllProfiles()
    const profile = store.getActiveProfile()
    this.activeProfile = profile

    if (!profile) {
      this.appStage = 'server_connect'
      return
    }

    this.systemInfo = store.parseCapabilities(profile)
    const token = await AssetTokenStore.getInstance().loadToken(profile.tokenRefKey)
    FlyTodoApiClient.getInstance().configure(profile.baseUrl, token)

    if (!token || !profile.userId) {
      // Silently refresh server info before showing AuthPage
      try {
        const info = await FlyTodoApiClient.getInstance().getSystemInfo()
        this.systemInfo = info
        store.updateCapabilities(profile.profileId, info)
      } catch (_) {
      }
      this.appStage = 'auth'
      return
    }

    // Load cached RDB data first (Stale-While-Revalidate)
    await this.loadCachedDataForProfile(profile)
    this.appStage = 'main'

    // Start foreground services & background refresh
    EventSseClient.getInstance().start()
    void this.refreshAllOnline()
  }

  private async loadCachedDataForProfile(profile: ServerProfile): Promise<void> {
    const rdb = FlyTodoRdbStore.getInstance()
    const cachedBooks = await rdb.loadBooks(profile.profileId)
    this.books = cachedBooks
    if (profile.lastActiveBookId) {
      this.activeBookId = profile.lastActiveBookId
    } else if (profile.defaultBookId) {
      this.activeBookId = profile.defaultBookId
    } else if (cachedBooks.length > 0) {
      this.activeBookId = cachedBooks[0].id
    }
    if (this.activeBookId) {
      const entryType = this.archivedMode === 'note' ? 'note' : 'event'
      this.events = await rdb.loadBookEvents(
        profile.profileId,
        this.activeBookId,
        this.archivedMode === 'archived',
        entryType
      )
    }
    this.notes = await rdb.loadBookEvents(profile.profileId, '', false, 'note')
    const cachedTodos = await rdb.loadCachedTodos(profile.profileId)
    if (cachedTodos.length > 0 && this.todos.length === 0) {
      this.todos = cachedTodos
    }
    await this.reloadDrafts()
  }

  async switchProfile(profileId: string): Promise<void> {
    const previous = this.activeProfile
    EventSseClient.getInstance().stop()
    await AudioPlaybackService.getInstance().stop()
    if (previous) {
      await HarmonyReminderManager.getInstance().cancelAllForProfile(previous.profileId)
    }

    // Reset in-memory state cleanly for strict isolation
    this.books = []
    this.bookTags = []
    this.selectedTagIds = []
    this.events = []
    this.notes = []
    this.notesBookFilterId = ''
    this.notesTags = []
    this.notesSelectedTagIds = []
    this.notesSearchQuery = ''
    this.todos = []
    this.drafts = []
    this.pendingDraftCount = 0
    this.activeBookId = ''
    this.todoBookFilterId = ''
    this.todoSearchQuery = ''

    const next = ServerProfileStore.getInstance().setActiveProfile(profileId)
    this.profiles = ServerProfileStore.getInstance().getAllProfiles()
    this.activeProfile = next
    await this.restoreActiveSession()
  }

  async onServerConnected(profile: ServerProfile, info: SystemInfoResponse): Promise<void> {
    this.profiles = ServerProfileStore.getInstance().getAllProfiles()
    this.activeProfile = profile
    this.systemInfo = info
    FlyTodoApiClient.getInstance().configure(profile.baseUrl, '')
    this.sessionExpiredNotice = ''
    this.appStage = 'auth'
  }

  async onAuthSucceeded(profile: ServerProfile): Promise<void> {
    this.profiles = ServerProfileStore.getInstance().getAllProfiles()
    this.activeProfile = profile
    this.sessionExpiredNotice = ''
    const token = await AssetTokenStore.getInstance().loadToken(profile.tokenRefKey)
    FlyTodoApiClient.getInstance().configure(profile.baseUrl, token)
    this.activeBookId = profile.lastActiveBookId || profile.defaultBookId
    this.appStage = 'main'
    EventSseClient.getInstance().start()
    await this.refreshAllOnline()
  }

  async logoutCurrentProfile(): Promise<void> {
    const profile = this.activeProfile
    try {
      await FlyTodoApiClient.getInstance().logout()
    } catch (_) {
    }
    EventSseClient.getInstance().stop()
    await AudioPlaybackService.getInstance().stop()
    if (profile) {
      await HarmonyReminderManager.getInstance().cancelAllForProfile(profile.profileId)
      await ServerProfileStore.getInstance().clearProfileToken(profile.profileId)
    }
    FlyTodoApiClient.getInstance().configure(profile?.baseUrl ?? '', '')
    this.books = []
    this.events = []
    this.notes = []
    this.todos = []
    this.bookTags = []
    this.notesTags = []
    this.appStage = 'auth'
  }

  private async handleUnauthorized(): Promise<void> {
    if (this.appStage !== 'main') {
      return
    }
    EventSseClient.getInstance().stop()
    this.sessionExpiredNotice = '登录凭据已失效或被其他设备撤销，请重新登录（离线草稿已安全保留）'
    this.appStage = 'auth'
  }

  onAppForeground(): void {
    if (this.appStage !== 'main' || !this.activeProfile) {
      return
    }
    EventSseClient.getInstance().onForeground()
    void DraftUploadScheduler.getInstance().processQueue(this.activeProfile.profileId)
    void this.compensatePendingAiEvents()
    void this.syncReminders()
  }

  onAppBackground(): void {
    EventSseClient.getInstance().onBackground()
  }

  async refreshAllOnline(): Promise<void> {
    const profile = this.activeProfile
    if (!profile) {
      return
    }
    try {
      const info = await FlyTodoApiClient.getInstance().getSystemInfo()
      this.systemInfo = info
      ServerProfileStore.getInstance().updateCapabilities(profile.profileId, info)
    } catch (_) {
    }

    try {
      const me = await FlyTodoApiClient.getInstance().getMe()
      ServerProfileStore.getInstance().updateUserInfo(profile.profileId, me)
      this.activeProfile = ServerProfileStore.getInstance().getActiveProfile()
    } catch (_) {
    }

    try {
      this.llmOptions = await FlyTodoApiClient.getInstance().listLlmOptions()
    } catch (_) {
      this.llmOptions = []
    }

    await this.refreshBooks()
    await this.refreshBookTags()
    await this.refreshEvents()
    await this.refreshNotes()
    await this.refreshTodos()
    await this.reloadDrafts()
    void DraftUploadScheduler.getInstance().processQueue(profile.profileId)
    void this.syncReminders()
  }

  async refreshBooks(): Promise<void> {
    const profile = this.activeProfile
    if (!profile) {
      return
    }
    try {
      const list = await FlyTodoApiClient.getInstance().listBooks()
      this.books = list
      await FlyTodoRdbStore.getInstance().replaceBooks(profile.profileId, list)
      let activeExists = false
      for (let i = 0; i < list.length; i++) {
        if (list[i].id === this.activeBookId) {
          activeExists = true
          break
        }
      }
      if (!activeExists && list.length > 0) {
        this.activeBookId = list[0].id
        ServerProfileStore.getInstance().updateLastActiveBook(profile.profileId, this.activeBookId)
      }
    } catch (err) {
      Logger.warn('AppState', `refreshBooks failed: ${JSON.stringify(err)}`)
    }
  }

  async selectActiveBook(bookId: string): Promise<void> {
    if (!bookId || this.activeBookId === bookId) {
      return
    }
    this.activeBookId = bookId
    this.selectedTagIds = []
    if (this.activeProfile) {
      ServerProfileStore.getInstance().updateLastActiveBook(this.activeProfile.profileId, bookId)
      const entryType = this.archivedMode === 'note' ? 'note' : 'event'
      const cached = await FlyTodoRdbStore.getInstance()
        .loadBookEvents(this.activeProfile.profileId, bookId, this.archivedMode === 'archived', entryType)
      this.events = cached
    }
    await this.refreshBookTags()
    await this.refreshEvents()
  }

  async refreshBookTags(): Promise<void> {
    if (!this.activeBookId) {
      this.bookTags = []
      return
    }
    try {
      this.bookTags = await FlyTodoApiClient.getInstance().listBookTags(this.activeBookId)
    } catch (err) {
      Logger.warn('AppState', `refreshBookTags failed: ${JSON.stringify(err)}`)
    }
  }

  toggleTagFilter(tagId: string): void {
    const idx = this.selectedTagIds.indexOf(tagId)
    const next = this.selectedTagIds.slice()
    if (idx >= 0) {
      next.splice(idx, 1)
    } else {
      next.push(tagId)
    }
    this.selectedTagIds = next
    void this.refreshEvents()
  }

  clearTagFilters(): void {
    if (this.selectedTagIds.length === 0) {
      return
    }
    this.selectedTagIds = []
    void this.refreshEvents()
  }

  setArchivedMode(mode: string): void {
    if (this.archivedMode === mode) {
      return
    }
    this.archivedMode = mode
    void this.refreshEvents()
  }

  setEventSearchQuery(q: string): void {
    this.eventSearchQuery = q
    void this.refreshEvents()
  }

  async refreshEvents(): Promise<void> {
    if (!this.activeBookId) {
      return
    }
    this.eventsLoading = true
    const entryType = this.archivedMode === 'note' ? 'note' : 'event'
    try {
      const resp = await FlyTodoApiClient.getInstance().listEvents({
        bookId: this.activeBookId,
        tagIds: this.selectedTagIds,
        entryType: entryType,
        archived: entryType === 'note' ? undefined : this.archivedMode,
        q: this.eventSearchQuery,
        page: 1,
        pageSize: 50
      })
      this.events = resp.items
      if (this.activeProfile && this.selectedTagIds.length === 0 && !this.eventSearchQuery.trim()) {
        await FlyTodoRdbStore.getInstance().replaceBookEvents(
          this.activeProfile.profileId,
          this.activeBookId,
          this.archivedMode === 'archived',
          resp.items,
          entryType
        )
      }
      this.dataVersion += 1
    } catch (err) {
      Logger.warn('AppState', `refreshEvents failed: ${JSON.stringify(err)}`)
    } finally {
      this.eventsLoading = false
    }
  }

  setNotesBookFilter(bookId: string): void {
    if (this.notesBookFilterId === bookId) {
      return
    }
    this.notesBookFilterId = bookId
    this.notesSelectedTagIds = []
    if (bookId) {
      void FlyTodoApiClient.getInstance().listBookTags(bookId).then((tags: TagItem[]): void => {
        this.notesTags = tags
      }).catch((): void => {
        this.notesTags = []
      })
    } else {
      this.notesTags = []
    }
    void this.refreshNotes()
  }

  toggleNotesTagFilter(tagId: string): void {
    const next = this.notesSelectedTagIds.slice()
    const idx = next.indexOf(tagId)
    if (idx >= 0) {
      next.splice(idx, 1)
    } else {
      next.push(tagId)
    }
    this.notesSelectedTagIds = next
    void this.refreshNotes()
  }

  clearNotesTagFilters(): void {
    if (this.notesSelectedTagIds.length === 0) {
      return
    }
    this.notesSelectedTagIds = []
    void this.refreshNotes()
  }

  setNotesSearchQuery(q: string): void {
    this.notesSearchQuery = q
    void this.refreshNotes()
  }

  async refreshNotes(): Promise<void> {
    this.notesLoading = true
    try {
      const resp = await FlyTodoApiClient.getInstance().listEvents({
        bookId: this.notesBookFilterId || undefined,
        tagIds: this.notesSelectedTagIds,
        entryType: 'note',
        q: this.notesSearchQuery,
        page: 1,
        pageSize: 60
      })
      this.notes = resp.items
      if (this.activeProfile && !this.notesBookFilterId && this.notesSelectedTagIds.length === 0 && !this.notesSearchQuery.trim()) {
        await FlyTodoRdbStore.getInstance().replaceBookEvents(
          this.activeProfile.profileId,
          '',
          false,
          resp.items,
          'note'
        )
      }
      this.dataVersion += 1
    } catch (err) {
      Logger.warn('AppState', `refreshNotes failed: ${JSON.stringify(err)}`)
    } finally {
      this.notesLoading = false
    }
  }

  async convertEventToNote(eventId: string): Promise<EventItem | undefined> {
    try {
      const converted = await FlyTodoApiClient.getInstance().convertEventToNote(eventId)
      this.upsertEventInList(converted)
      await Promise.all([
        this.refreshBooks(),
        this.refreshTodos(),
        this.refreshNotes()
      ])
      void this.syncReminders()
      this.showToast('已转化为笔记，原待办已沉淀至正文')
      return converted
    } catch (err) {
      Logger.warn('AppState', `convertEventToNote failed: ${JSON.stringify(err)}`)
      this.showToast((err as Error).message || '转化为笔记失败')
      return undefined
    }
  }

  upsertEventInList(ev: EventItem): void {
    const evEntryType = ev.entry_type || 'event'
    const currentTabEntryType = this.archivedMode === 'note' ? 'note' : 'event'
    const matchesBook = !this.activeBookId || ev.book_id === this.activeBookId
    const matchesType = evEntryType === currentTabEntryType
    const matchesArchive = currentTabEntryType === 'note' || ((this.archivedMode === 'archived') === ev.is_archived)

    const next: EventItem[] = []
    let found = false
    for (let i = 0; i < this.events.length; i++) {
      if (this.events[i].id === ev.id) {
        found = true
        if (matchesBook && matchesType && matchesArchive) {
          next.push(ev)
        }
      } else {
        next.push(this.events[i])
      }
    }
    if (!found && matchesBook && matchesType && matchesArchive) {
      next.unshift(ev)
    }
    this.events = next

    // Also keep global notes list synchronized
    const matchesNotesBook = !this.notesBookFilterId || ev.book_id === this.notesBookFilterId
    const nextNotes: EventItem[] = []
    let foundNote = false
    for (let i = 0; i < this.notes.length; i++) {
      if (this.notes[i].id === ev.id) {
        foundNote = true
        if (evEntryType === 'note' && matchesNotesBook) {
          nextNotes.push(ev)
        }
      } else {
        nextNotes.push(this.notes[i])
      }
    }
    if (!foundNote && evEntryType === 'note' && matchesNotesBook) {
      nextNotes.unshift(ev)
    }
    this.notes = nextNotes
    this.dataVersion += 1
  }

  removeEventFromList(eventId: string): void {
    const next: EventItem[] = []
    for (let i = 0; i < this.events.length; i++) {
      if (this.events[i].id !== eventId) {
        next.push(this.events[i])
      }
    }
    this.events = next

    const nextNotes: EventItem[] = []
    for (let i = 0; i < this.notes.length; i++) {
      if (this.notes[i].id !== eventId) {
        nextNotes.push(this.notes[i])
      }
    }
    this.notes = nextNotes
    this.dataVersion += 1
  }

  setTodoView(view: string): void {
    if (this.todoView === view) {
      return
    }
    this.todoView = view
    void this.refreshTodos()
  }

  setTodoBookFilter(bookId: string): void {
    if (this.todoBookFilterId === bookId) {
      return
    }
    this.todoBookFilterId = bookId
    void this.refreshTodos()
  }

  setTodoSearchQuery(q: string): void {
    if (this.todoSearchQuery === q) {
      return
    }
    this.todoSearchQuery = q
    void this.refreshTodos()
  }

  async refreshTodos(): Promise<void> {
    this.todosLoading = true
    try {
      const resp = await FlyTodoApiClient.getInstance().listTodos({
        view: this.todoView,
        bookId: this.todoBookFilterId || undefined,
        q: this.todoSearchQuery || undefined
      })
      this.todos = resp.items

      const overdueResp = await FlyTodoApiClient.getInstance().listTodos({
        view: 'overdue',
        bookId: this.todoBookFilterId || undefined
      })
      this.overdueCount = overdueResp.total
      this.dataVersion += 1
    } catch (err) {
      Logger.warn('AppState', `refreshTodos failed: ${JSON.stringify(err)}`)
    } finally {
      this.todosLoading = false
    }
  }

  async toggleTodoStatus(todo: TodoItem): Promise<TodoItem | undefined> {
    const nextStatus = todo.status === 'done' ? 'pending' : 'done'
    try {
      const updated = await FlyTodoApiClient.getInstance().updateTodo(todo.id, { status: nextStatus })
      await this.refreshTodos()
      await this.refreshBooks()
      if (todo.event_id) {
        try {
          const ev = await FlyTodoApiClient.getInstance().getEventDetail(todo.event_id)
          this.upsertEventInList(ev)
        } catch (_) {
        }
      }
      void this.syncReminders()
      return updated
    } catch (err) {
      Logger.warn('AppState', `toggleTodoStatus failed: ${JSON.stringify(err)}`)
      this.showToast('更新待办状态失败')
      return undefined
    }
  }

  async reloadDrafts(): Promise<void> {
    if (!this.activeProfile) {
      this.drafts = []
      this.pendingDraftCount = 0
      return
    }
    const list = await FlyTodoRdbStore.getInstance().loadDrafts(this.activeProfile.profileId)
    this.drafts = list
    this.pendingDraftCount = list.length
  }

  async syncReminders(): Promise<void> {
    if (!this.activeProfile) {
      return
    }
    this.scheduledReminderCount = await HarmonyReminderManager.getInstance()
      .syncAndSchedule(this.activeProfile.profileId)
  }

  private handleSseMessage(eventName: string, payload: SseEventPayload): void {
    Logger.info('AppState', `SSE event=${eventName} event_id=${payload.event_id ?? ''}`)
    if (eventName === 'event.ai_processing' ||
      eventName === 'event.ai_completed' ||
      eventName === 'event.ai_failed') {
      if (payload.event_id) {
        void FlyTodoApiClient.getInstance().getEventDetail(payload.event_id).then((ev: EventItem): void => {
          this.upsertEventInList(ev)
        }).catch((): void => {})
      }
      if (eventName === 'event.ai_completed') {
        void this.refreshBooks()
        void this.refreshBookTags()
        void this.refreshTodos()
        void this.syncReminders()
        this.showToast(`AI 已完成总结：${payload.title || '新事件'}`)
      }
    }
  }

  private async compensatePendingAiEvents(): Promise<void> {
    const pendingIds: string[] = []
    for (let i = 0; i < this.events.length; i++) {
      const st = this.events[i].ai_status
      if (st === 'pending' || st === 'processing') {
        pendingIds.push(this.events[i].id)
      }
    }
    if (pendingIds.length === 0) {
      return
    }
    let anyCompleted = false
    for (let i = 0; i < pendingIds.length; i++) {
      try {
        const fresh = await FlyTodoApiClient.getInstance().getEventDetail(pendingIds[i])
        this.upsertEventInList(fresh)
        if (fresh.ai_status === 'completed') {
          anyCompleted = true
        }
      } catch (_) {
      }
    }
    if (anyCompleted) {
      void this.refreshTodos()
      void this.refreshBookTags()
      void this.syncReminders()
    }
  }
}
