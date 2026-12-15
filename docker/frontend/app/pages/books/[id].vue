<script setup lang="ts">
import type {
  EventBookDetail,
  EventBookItem,
  EventImageItem,
  EventItem,
  EventListResponse,
  TagItem,
  TodoItem,
  TodoListResponse,
  TodoPriority,
  TodoStatus,
  TodoUpdateRequest,
} from '~/types/api'

const route = useRoute()
const router = useRouter()
const { apiFetch, resolveAssetUrl } = useApi()
const { books, llmOptions, hasAvailableLlm, refreshBooks } = useAuth()
const { onEventStream } = useEventsStream()
const toast = useToast()

const bookId = computed(() => String(route.params.id || ''))

const book = ref<EventBookDetail | null>(null)
const loadingBook = ref(true)
const loadError = ref('')

const activeTab = ref<'events' | 'todos' | 'notes'>('events')
const archiveFilter = ref<'active' | 'archived'>('active')
const archivingEventId = ref<string | null>(null)
const convertingEventId = ref<string | null>(null)
const pendingDeleteEvent = ref<EventItem | null>(null)
const deleteEventTodos = ref(true)
const deletingEvent = ref(false)
const selectedTagIds = ref<string[]>([])
const searchQuery = ref('')

// 事件流
const events = ref<EventItem[]>([])
const eventsTotal = ref(0)
const eventsPage = ref(1)
const pageSize = 20
const loadingEvents = ref(false)
const analyzingEventId = ref<string | null>(null)

// 事件簿下的笔记
const bookNotes = ref<EventItem[]>([])
const bookNotesTotal = ref(0)
const loadingNotes = ref(false)

// 待办清单
const todos = ref<TodoItem[]>([])
const loadingTodos = ref(false)
const quickTodoTitle = ref('')
const quickTodoPriority = ref<TodoPriority>('medium')
const quickTodoDueLocal = ref('')
const creatingTodo = ref(false)

// 弹窗状态
const showEditBookModal = ref(false)
const showComposerModal = ref(false)
const showDeleteBookModal = ref(false)
const deleteStrategy = ref<'move_to_default' | 'cascade_delete'>('move_to_default')
const deletingBook = ref(false)

// 标签管理弹窗
const showTagModal = ref(false)
const newTagName = ref('')
const newTagColor = ref('#2563EB')
const creatingTag = ref(false)
const editingTagId = ref<string | null>(null)
const editTagName = ref('')
const editTagColor = ref('#2563EB')
const savingTagId = ref<string | null>(null)

// 图片灯箱
const lightboxOpen = ref(false)
const lightboxImages = ref<EventImageItem[]>([])
const lightboxIndex = ref(0)

const TAG_COLORS = [
  '#2563EB',
  '#10B981',
  '#7C3AED',
  '#D97706',
  '#DC2626',
  '#DB2777',
  '#0891B2',
  '#475569',
]

function getErrMsg(err: unknown, fallback: string): string {
  if (err instanceof Error && err.message) return err.message
  return fallback
}

function formatDateTime(value?: string | null): string {
  if (!value) return ''
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  const now = new Date()
  const sameDay =
    d.getFullYear() === now.getFullYear()
    && d.getMonth() === now.getMonth()
    && d.getDate() === now.getDate()
  const hh = String(d.getHours()).padStart(2, '0')
  const mm = String(d.getMinutes()).padStart(2, '0')
  if (sameDay) return `今天 ${hh}:${mm}`
  return `${d.getMonth() + 1}月${d.getDate()}日 ${hh}:${mm}`
}

function toDatetimeLocal(iso?: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function isTodoOverdue(todo: TodoItem): boolean {
  if (!todo.due_at || todo.status === 'done' || todo.status === 'archived') return false
  return new Date(todo.due_at).getTime() < Date.now()
}

function eventDisplayTitle(ev: EventItem): string {
  if (ev.title && ev.title.trim()) return ev.title.trim()
  if (ev.note && ev.note.trim()) {
    const line = ev.note.trim().split('\n')[0] || ''
    return line.length > 36 ? `${line.slice(0, 36)}...` : line
  }
  return `事件记录 · ${formatDateTime(ev.created_at)}`
}

function eventListBrief(ev: EventItem): string {
  if (ev.ai_brief && ev.ai_brief.trim()) return ev.ai_brief.trim()
  if (!ev.ai_summary || !ev.ai_summary.trim()) return ''
  const lines = ev.ai_summary.replace(/\r\n?/g, '\n').split('\n').map(l => l.trim())
  const picked: string[] = []
  for (const line of lines) {
    if (!line || line.startsWith('#') || line.startsWith('```') || line.startsWith('|') || /^[-*_]{3,}$/.test(line)) {
      if (picked.length) break
      continue
    }
    const clean = line
      .replace(/^[-*•>]\s+/, '')
      .replace(/\[([^\]]+)\]\(([^)]+)\)/g, '$1')
      .replace(/[`*_~]+/g, '')
      .trim()
    if (!clean) continue
    picked.push(clean)
    if (picked.join(' ').length >= 90 || picked.length >= 2) break
  }
  const text = picked.join(' ').trim()
  return text.length > 120 ? `${text.slice(0, 119)}…` : text
}

function aiStatusInfo(ev: EventItem): { label: string; cls: string } {
  if (ev.save_mode === 'raw' && ev.ai_status === 'none') {
    return { label: '原样保存', cls: 'raw' }
  }
  switch (ev.ai_status) {
    case 'pending':
      return { label: '等待 AI 分析', cls: 'pending' }
    case 'processing':
      return { label: 'AI 分析中...', cls: 'processing' }
    case 'completed':
      return { label: 'AI 已分析', cls: 'ai' }
    case 'failed':
      return { label: 'AI 分析失败', cls: 'failed' }
    default:
      return { label: '原样保存', cls: 'raw' }
  }
}

function priorityLabel(p: TodoPriority): string {
  if (p === 'high') return '高'
  if (p === 'low') return '低'
  return '中'
}

const bookCoverSrc = computed(() => {
  const url = book.value?.cover_thumb_url || book.value?.cover_url
  return url ? resolveAssetUrl(url) : ''
})

const bookInitial = computed(() => {
  const name = book.value?.name?.trim() || '簿'
  return name.slice(0, 1).toUpperCase()
})

async function loadBookDetail(silent = false) {
  if (!bookId.value) return
  if (!silent) {
    loadingBook.value = true
    loadError.value = ''
  }
  try {
    book.value = await apiFetch<EventBookDetail>(`/api/v1/books/${bookId.value}`)
  }
  catch (err) {
    loadError.value = getErrMsg(err, '无法加载事件簿详情')
    if (!silent) toast.error(loadError.value)
  }
  finally {
    if (!silent) loadingBook.value = false
  }
}

async function loadEvents(page = 1, append = false, silent = false) {
  if (!bookId.value) return
  if (!silent) loadingEvents.value = true
  try {
    const query: Record<string, string | number> = {
      book_id: bookId.value,
      archived: archiveFilter.value,
      page,
      page_size: pageSize,
    }
    if (selectedTagIds.value.length > 0) {
      query.tag_ids = selectedTagIds.value.join(',')
    }
    if (searchQuery.value.trim()) {
      query.q = searchQuery.value.trim()
    }
    const res = await apiFetch<EventListResponse>('/api/v1/events', { query })
    eventsPage.value = res.page
    eventsTotal.value = res.total
    events.value = append ? [...events.value, ...res.items] : res.items
  }
  catch (err) {
    if (!silent) toast.error(getErrMsg(err, '加载事件列表失败'))
  }
  finally {
    if (!silent) loadingEvents.value = false
  }
}

async function loadTodos(silent = false) {
  if (!bookId.value) return
  if (!silent) loadingTodos.value = true
  try {
    const query: Record<string, string> = {
      book_id: bookId.value,
      view: 'all',
    }
    if (selectedTagIds.value.length > 0) {
      query.tag_ids = selectedTagIds.value.join(',')
    }
    if (searchQuery.value.trim()) {
      query.q = searchQuery.value.trim()
    }
    const res = await apiFetch<TodoListResponse>('/api/v1/todos', { query })
    todos.value = res.items
  }
  catch (err) {
    if (!silent) toast.error(getErrMsg(err, '加载待办清单失败'))
  }
  finally {
    if (!silent) loadingTodos.value = false
  }
}

async function loadBookNotes(silent = false) {
  if (!bookId.value) return
  if (!silent) loadingNotes.value = true
  try {
    const query: Record<string, string | number> = {
      book_id: bookId.value,
      entry_type: 'note',
      archived: 'all',
      page: 1,
      page_size: 50,
    }
    if (selectedTagIds.value.length > 0) {
      query.tag_ids = selectedTagIds.value.join(',')
    }
    if (searchQuery.value.trim()) {
      query.q = searchQuery.value.trim()
    }
    const res = await apiFetch<EventListResponse>('/api/v1/events', { query })
    bookNotesTotal.value = res.total
    bookNotes.value = res.items
  }
  catch (err) {
    if (!silent) toast.error(getErrMsg(err, '加载笔记列表失败'))
  }
  finally {
    if (!silent) loadingNotes.value = false
  }
}

async function convertEventToNote(ev: EventItem) {
  if (convertingEventId.value) return
  const todoCount = ev.todos.length
  convertingEventId.value = ev.id
  try {
    await apiFetch<EventItem>(`/api/v1/events/${ev.id}/convert-to-note`, {
      method: 'POST',
    })
    events.value = events.value.filter(item => item.id !== ev.id)
    eventsTotal.value = Math.max(0, eventsTotal.value - 1)
    await Promise.all([loadBookDetail(true), loadBookNotes(true), loadTodos(true), refreshBooks()])
    toast.success(
      todoCount > 0
        ? `已转化为笔记，${todoCount} 条待办已转为普通记录`
        : '已转化为笔记',
    )
  }
  catch (err) {
    toast.error(getErrMsg(err, '转化为笔记失败'))
  }
  finally {
    convertingEventId.value = null
  }
}

async function toggleEventArchive(ev: EventItem) {
  archivingEventId.value = ev.id
  const targetArchived = !ev.is_archived
  try {
    await apiFetch<EventItem>(`/api/v1/events/${ev.id}`, {
      method: 'PATCH',
      body: {
        is_archived: targetArchived,
        archive_todos: targetArchived,
      },
    })
    events.value = events.value.filter(item => item.id !== ev.id)
    eventsTotal.value = Math.max(0, eventsTotal.value - 1)
    await Promise.all([loadBookDetail(true), loadTodos(true), refreshBooks()])
    toast.success(targetArchived ? '已标记搞定并放入归档' : '已取消归档')
  }
  catch (err) {
    toast.error(getErrMsg(err, '更新归档状态失败'))
  }
  finally {
    archivingEventId.value = null
  }
}

function setArchiveFilter(next: 'active' | 'archived') {
  if (archiveFilter.value === next) return
  archiveFilter.value = next
  loadEvents(1)
}

function openDeleteEventModal(ev: EventItem) {
  pendingDeleteEvent.value = ev
  deleteEventTodos.value = true
}

async function confirmDeleteEvent() {
  const target = pendingDeleteEvent.value
  if (!target || deletingEvent.value) return
  deletingEvent.value = true
  try {
    await apiFetch(`/api/v1/events/${target.id}`, {
      method: 'DELETE',
      query: { delete_todos: deleteEventTodos.value },
    })
    events.value = events.value.filter(item => item.id !== target.id)
    if (target.entry_type === 'note') {
      bookNotes.value = bookNotes.value.filter(item => item.id !== target.id)
      bookNotesTotal.value = Math.max(0, bookNotesTotal.value - 1)
    }
    else {
      eventsTotal.value = Math.max(0, eventsTotal.value - 1)
    }
    pendingDeleteEvent.value = null
    toast.success(target.entry_type === 'note' ? '笔记已删除' : '事件已删除')
    await Promise.all([loadBookDetail(true), loadBookNotes(true), loadTodos(true), refreshBooks()])
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除事件失败'))
  }
  finally {
    deletingEvent.value = false
  }
}

async function refreshAll(silent = false) {
  await Promise.all([
    loadBookDetail(silent),
    loadEvents(1, false, silent),
    loadBookNotes(silent),
    loadTodos(silent),
  ])
}

// 标签筛选
function toggleTagFilter(tagId: string) {
  if (selectedTagIds.value.includes(tagId)) {
    selectedTagIds.value = selectedTagIds.value.filter(id => id !== tagId)
  }
  else {
    selectedTagIds.value = [...selectedTagIds.value, tagId]
  }
}

function clearTagFilter() {
  selectedTagIds.value = []
}

let searchDebounce: number | null = null
watch(
  () => searchQuery.value,
  () => {
    if (!import.meta.client) return
    if (searchDebounce !== null) window.clearTimeout(searchDebounce)
    searchDebounce = window.setTimeout(() => {
      loadEvents(1, false)
      loadBookNotes()
      loadTodos()
    }, 260)
  },
)

watch(
  () => selectedTagIds.value.join(','),
  () => {
    loadEvents(1, false)
    loadBookNotes()
    loadTodos()
  },
)

watch(
  () => bookId.value,
  () => {
    selectedTagIds.value = []
    searchQuery.value = ''
    activeTab.value = 'events'
    refreshAll()
  },
  { immediate: true },
)

// SSE 实时监听 AI 状态变更，自动静默刷新
onEventStream((msg) => {
  const belongsToCurrent =
    !msg.book_id
    || msg.book_id === bookId.value
    || events.value.some(ev => ev.id === msg.event_id)
  if (!belongsToCurrent) return

  if (msg.type === 'event.ai_completed') {
    toast.success('事件 AI 分析已完成')
  }
  else if (msg.type === 'event.ai_failed') {
    toast.error(msg.ai_error ? `AI 分析失败：${msg.ai_error}` : '事件 AI 分析失败')
  }
  refreshAll(true)
  refreshBooks()
})

// 灯箱
function openLightbox(images: EventImageItem[], index: number) {
  lightboxImages.value = images
  lightboxIndex.value = index
  lightboxOpen.value = true
}

// 事件创建/事件簿编辑回调
async function handleEventCreated() {
  await Promise.all([refreshAll(true), refreshBooks()])
}

async function handleBookSaved(saved: EventBookItem) {
  if (saved.id === bookId.value) {
    await Promise.all([loadBookDetail(true), loadEvents(1, false, true)])
  }
  await refreshBooks()
}

// 删除事件簿
function openDeleteBookModal() {
  deleteStrategy.value = 'move_to_default'
  showDeleteBookModal.value = true
}

async function confirmDeleteBook() {
  if (!book.value || book.value.is_default) return
  deletingBook.value = true
  try {
    await apiFetch(`/api/v1/books/${book.value.id}`, {
      method: 'DELETE',
      query: { strategy: deleteStrategy.value },
    })
    showDeleteBookModal.value = false
    toast.success(
      deleteStrategy.value === 'move_to_default'
        ? '事件簿已删除，原事件与待办已安全迁回默认事件簿'
        : '事件簿及关联内容已彻底删除',
    )
    await refreshBooks()
    const defaultBook = books.value.find(b => b.is_default)
    await router.push(defaultBook ? `/books/${defaultBook.id}` : '/')
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除事件簿失败'))
  }
  finally {
    deletingBook.value = false
  }
}

// 事件流内操作：补跑 AI
async function triggerAnalyze(ev: EventItem) {
  if (!hasAvailableLlm.value && llmOptions.value.length === 0) {
    toast.info('尚未配置可用大模型，请联系管理员在管理后台配置')
    return
  }
  analyzingEventId.value = ev.id
  try {
    const updated = await apiFetch<EventItem>(`/api/v1/events/${ev.id}/analyze`, {
      method: 'POST',
      body: { strategy: 'replace_uncompleted' },
    })
    events.value = events.value.map(item => (item.id === updated.id ? updated : item))
    toast.success('已加入 AI 异步分析队列')
  }
  catch (err) {
    toast.error(getErrMsg(err, '触发 AI 分析失败'))
  }
  finally {
    analyzingEventId.value = null
  }
}

// 事件流 & 待办 Tab 通用：切换待办完成
async function toggleTodoDone(todo: TodoItem) {
  const nextStatus: TodoStatus = todo.status === 'done' ? 'pending' : 'done'
  try {
    const updated = await apiFetch<TodoItem>(`/api/v1/todos/${todo.id}`, {
      method: 'PATCH',
      body: { status: nextStatus } as TodoUpdateRequest,
    })
    syncTodoInLists(updated)
    await Promise.all([loadBookDetail(true), refreshBooks()])
  }
  catch (err) {
    toast.error(getErrMsg(err, '更新待办状态失败'))
  }
}

function syncTodoInLists(updated: TodoItem) {
  todos.value = todos.value.map(t => (t.id === updated.id ? updated : t))
  events.value = events.value.map(ev => ({
    ...ev,
    todos: ev.todos.map(t => (t.id === updated.id ? updated : t)),
  }))
}

async function updateTodoInline(todo: TodoItem, patch: TodoUpdateRequest) {
  try {
    const updated = await apiFetch<TodoItem>(`/api/v1/todos/${todo.id}`, {
      method: 'PATCH',
      body: patch,
    })
    syncTodoInLists(updated)
    if (patch.status) {
      await Promise.all([loadBookDetail(true), refreshBooks()])
    }
  }
  catch (err) {
    toast.error(getErrMsg(err, '修改待办失败'))
  }
}

async function handleTodoDueChange(todo: TodoItem, rawValue: string) {
  if (!rawValue) {
    await updateTodoInline(todo, { clear_due_at: true })
    return
  }
  const iso = new Date(rawValue).toISOString()
  await updateTodoInline(todo, { due_at: iso })
}

async function deleteTodoItem(todo: TodoItem) {
  if (!window.confirm(`确定删除待办「${todo.title}」吗？`)) return
  try {
    await apiFetch(`/api/v1/todos/${todo.id}`, { method: 'DELETE' })
    todos.value = todos.value.filter(t => t.id !== todo.id)
    events.value = events.value.map(ev => ({
      ...ev,
      todos: ev.todos.filter(t => t.id !== todo.id),
    }))
    toast.success('待办已删除')
    await Promise.all([loadBookDetail(true), refreshBooks()])
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除待办失败'))
  }
}

async function createQuickTodo() {
  const title = quickTodoTitle.value.trim()
  if (!title || !bookId.value) return
  creatingTodo.value = true
  try {
    const created = await apiFetch<TodoItem>('/api/v1/todos', {
      method: 'POST',
      body: {
        book_id: bookId.value,
        title,
        priority: quickTodoPriority.value,
        due_at: quickTodoDueLocal.value ? new Date(quickTodoDueLocal.value).toISOString() : null,
      },
    })
    todos.value = [created, ...todos.value]
    quickTodoTitle.value = ''
    quickTodoDueLocal.value = ''
    toast.success('待办已添加')
    await Promise.all([loadBookDetail(true), refreshBooks()])
  }
  catch (err) {
    toast.error(getErrMsg(err, '新增待办失败'))
  }
  finally {
    creatingTodo.value = false
  }
}

// 标签管理弹窗操作
async function createBookTag() {
  const name = newTagName.value.trim()
  if (!name || !bookId.value) return
  creatingTag.value = true
  try {
    await apiFetch<TagItem>(`/api/v1/books/${bookId.value}/tags`, {
      method: 'POST',
      body: { name, color: newTagColor.value },
    })
    newTagName.value = ''
    toast.success(`已新增标签 #${name}`)
    await loadBookDetail(true)
  }
  catch (err) {
    toast.error(getErrMsg(err, '创建标签失败'))
  }
  finally {
    creatingTag.value = false
  }
}

function startEditTag(tag: TagItem) {
  editingTagId.value = tag.id
  editTagName.value = tag.name
  editTagColor.value = tag.color || '#2563EB'
}

async function saveEditTag(tag: TagItem) {
  const name = editTagName.value.trim()
  if (!name || !bookId.value) return
  savingTagId.value = tag.id
  try {
    await apiFetch<TagItem>(`/api/v1/books/${bookId.value}/tags/${tag.id}`, {
      method: 'PATCH',
      body: { name, color: editTagColor.value },
    })
    editingTagId.value = null
    toast.success('标签已更新')
    await Promise.all([loadBookDetail(true), loadEvents(1, false, true)])
  }
  catch (err) {
    toast.error(getErrMsg(err, '更新标签失败'))
  }
  finally {
    savingTagId.value = null
  }
}

async function deleteBookTag(tag: TagItem) {
  if (!bookId.value) return
  if (!window.confirm(`确定删除标签「#${tag.name}」吗？删除后不会删除事件本身。`)) return
  try {
    await apiFetch(`/api/v1/books/${bookId.value}/tags/${tag.id}`, {
      method: 'DELETE',
    })
    selectedTagIds.value = selectedTagIds.value.filter(id => id !== tag.id)
    toast.success('标签已删除')
    await Promise.all([loadBookDetail(true), loadEvents(1, false, true), loadTodos(true)])
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除标签失败'))
  }
}
</script>

<template>
  <AppShell
    v-slot="{ openComposer, openBookModal }"
    :active-book-id="bookId"
    :composer-book-id="bookId"
    @event-created="handleEventCreated"
    @book-saved="handleBookSaved"
  >
    <div class="book-page">
      <div v-if="loadingBook && !book" class="state-box">
        正在加载事件簿...
      </div>

      <div v-else-if="loadError && !book" class="state-box">
        <p>{{ loadError }}</p>
        <NuxtLink to="/" class="btn-secondary">返回工作台</NuxtLink>
      </div>

      <template v-else-if="book">
        <!-- 顶部事件簿信息头 -->
        <header class="book-header">
          <div class="book-head-left">
            <div
              class="book-cover"
              :style="!bookCoverSrc ? { background: book.cover_color || '#2563EB' } : undefined"
            >
              <img v-if="bookCoverSrc" :src="bookCoverSrc" :alt="book.name">
              <span v-else>{{ bookInitial }}</span>
            </div>
            <div class="book-title-wrap">
              <div class="book-title-row">
                <h1 class="book-title">{{ book.name }}</h1>
                <span v-if="book.is_default" class="default-pill">默认事件簿</span>
              </div>
              <p class="book-desc">
                {{ book.description || '暂无简介，点击右侧「编辑」完善封面与说明' }}
              </p>
              <div class="book-stats">
                <span>{{ book.event_count }} 条事件</span>
                <span>·</span>
                <span>{{ book.pending_todo_count }} 项未完成待办</span>
                <span>·</span>
                <button type="button" class="book-stat-link" @click="activeTab = 'notes'">
                  {{ book.note_count || 0 }} 篇笔记
                </button>
                <span>·</span>
                <button type="button" class="book-stat-link" @click="showTagModal = true">
                  {{ book.tags.length }} 个标签
                </button>
              </div>
            </div>
          </div>

          <div class="header-actions">
            <button type="button" class="btn-secondary" @click="showTagModal = true">
              # 管理标签
            </button>
            <button type="button" class="btn-secondary" @click="openBookModal(book)">
              编辑事件簿
            </button>
            <button
              v-if="!book.is_default"
              class="btn-secondary btn-danger-outline"
              @click="openDeleteBookModal"
            >
              删除
            </button>
            <button class="btn-primary" @click="openComposer({ bookId })">
              + 记录事件
            </button>
          </div>
        </header>

        <!-- 标签筛选条 + Tab 切换 + 搜索 -->
        <section class="toolbar">
          <div class="tag-bar">
            <button
              class="tag-btn"
              :class="{ active: selectedTagIds.length === 0 }"
              @click="clearTagFilter"
            >
              全部
            </button>
            <button
              v-for="tag in book.tags"
              :key="tag.id"
              class="tag-btn"
              :class="{ active: selectedTagIds.includes(tag.id) }"
              @click="toggleTagFilter(tag.id)"
            >
              <span class="tag-dot" :style="{ background: tag.color || '#2563EB' }" />
              <span>{{ tag.name }}</span>
              <span class="tag-count">{{ tag.event_count }}</span>
            </button>
            <button class="tag-manage-btn" @click="showTagModal = true">
              管理标签
            </button>
          </div>

          <div class="toolbar-right">
            <input
              v-model="searchQuery"
              type="search"
              class="search-input"
              placeholder="搜索标题、简介、总结或待办..."
            >
            <div v-if="activeTab === 'events'" class="seg">
              <button :class="{ active: archiveFilter === 'active' }" @click="setArchiveFilter('active')">
                进行中
              </button>
              <button :class="{ active: archiveFilter === 'archived' }" @click="setArchiveFilter('archived')">
                已归档
              </button>
            </div>
            <div class="seg book-view-seg">
              <button :class="{ active: activeTab === 'events' }" @click="activeTab = 'events'">
                事件流 ({{ eventsTotal }})
              </button>
              <button :class="{ active: activeTab === 'todos' }" @click="activeTab = 'todos'">
                待办清单 ({{ todos.length }})
              </button>
              <button :class="{ active: activeTab === 'notes' }" @click="activeTab = 'notes'">
                笔记 ({{ bookNotesTotal }})
              </button>
            </div>
          </div>
        </section>

        <!-- Tab 1: 事件流 -->
        <section v-if="activeTab === 'events'" class="event-feed">
          <div v-if="loadingEvents && !events.length" class="state-box">
            正在加载事件流...
          </div>

          <div v-else-if="!events.length" class="empty-card">
            <p class="empty-title">
              {{ selectedTagIds.length || searchQuery ? '没有符合筛选条件的事件' : '该事件簿还没有记录任何事件' }}
            </p>
            <p class="empty-desc">
              支持上传多张聊天截图、白板照片或直接按 Ctrl+V / Cmd+V 粘贴截图，AI 将自动总结并提取待办。
            </p>
            <div class="empty-actions">
              <button v-if="selectedTagIds.length || searchQuery" class="btn-secondary" @click="clearTagFilter(); searchQuery = ''">
                清空筛选
              </button>
              <button class="btn-primary" @click="openComposer({ bookId })">
                + 记录第一条事件
              </button>
            </div>
          </div>

          <template v-else>
            <article v-for="ev in events" :key="ev.id" class="event-block" :class="{ 'is-archived': ev.is_archived }">
              <div class="event-top">
                <div class="event-head-main">
                  <NuxtLink :to="`/events/${ev.id}`" class="event-title">
                    {{ eventDisplayTitle(ev) }}
                  </NuxtLink>
                  <div class="event-meta">
                    <span>{{ formatDateTime(ev.created_at) }}</span>
                    <span>·</span>
                    <span v-if="ev.is_archived" class="mode-pill success">已搞定</span>
                    <span class="mode-pill" :class="aiStatusInfo(ev).cls">
                      {{ aiStatusInfo(ev).label }}
                    </span>
                    <span v-if="ev.ai_provider_name && ev.ai_status === 'completed'" class="provider-hint">
                      {{ ev.ai_provider_name }}
                    </span>
                    <span
                      v-for="tag in ev.tags"
                      :key="tag.id"
                      class="meta-tag"
                      :style="{ color: tag.color || 'var(--accent-blue)' }"
                    >
                      #{{ tag.name }}
                    </span>
                  </div>
                </div>

                <div class="event-actions">
                  <button
                    type="button"
                    class="btn-secondary btn-sm"
                    :disabled="archivingEventId === ev.id"
                    @click="toggleEventArchive(ev)"
                  >
                    {{ ev.is_archived ? '取消归档' : '✓ 搞定' }}
                  </button>
                  <button
                    type="button"
                    class="btn-secondary btn-sm"
                    :disabled="convertingEventId === ev.id"
                    @click="convertEventToNote(ev)"
                  >
                    {{ convertingEventId === ev.id ? '转化中...' : '转化为笔记' }}
                  </button>
                  <button
                    v-if="!ev.is_archived && (ev.ai_status === 'none' || ev.ai_status === 'failed')"
                    class="btn-text accent"
                    :disabled="analyzingEventId === ev.id"
                    @click="triggerAnalyze(ev)"
                  >
                    {{ analyzingEventId === ev.id ? '提交中...' : (ev.ai_status === 'failed' ? '重试 AI' : 'AI 分析') }}
                  </button>
                  <NuxtLink :to="`/events/${ev.id}`" class="btn-text">
                    打开
                  </NuxtLink>
                  <button
                    type="button"
                    class="btn-text danger"
                    @click="openDeleteEventModal(ev)"
                  >
                    删除
                  </button>
                </div>
              </div>

              <!-- 多图缩略图 -->
              <div v-if="ev.images.length" class="photo-row">
                <button
                  v-for="(img, idx) in ev.images"
                  :key="img.id"
                  type="button"
                  class="photo-thumb"
                  @click="openLightbox(ev.images, idx)"
                >
                  <img
                    :src="resolveAssetUrl(img.thumb_url || img.original_url)"
                    :alt="img.original_filename || `图片 ${idx + 1}`"
                    loading="lazy"
                  >
                </button>
              </div>

              <!-- 音频附件 -->
              <EventAudioList v-if="ev.audios && ev.audios.length > 0" :audios="ev.audios" :compact="true" />

              <!-- 列表项正文：有 AI 总结展示简洁摘要，原样保存/无总结展示正文内容（支持 Markdown） -->
              <div v-if="eventListBrief(ev)" class="brief-text">
                {{ eventListBrief(ev) }}
              </div>
              <div v-else-if="ev.note" class="note-md-box">
                <MarkdownView :content="ev.note" :compact="true" />
              </div>

              <!-- AI 失败原因 -->
              <div v-if="ev.ai_status === 'failed' && ev.ai_error" class="ai-error-box">
                AI 解析失败：{{ ev.ai_error }}
              </div>

              <!-- 关联待办列表 -->
              <div v-if="ev.todos.length" class="todo-list">
                <div
                  v-for="todo in ev.todos"
                  :key="todo.id"
                  class="todo-item"
                  :class="{ done: todo.status === 'done' }"
                  @click="toggleTodoDone(todo)"
                >
                  <div class="todo-left">
                    <span class="chk">{{ todo.status === 'done' ? '✓' : '' }}</span>
                    <span class="priority-dot" :class="`p-${todo.priority}`" :title="`优先级：${priorityLabel(todo.priority)}`" />
                    <span class="todo-name">{{ todo.title }}</span>
                  </div>
                  <span class="todo-due" :class="{ urgent: isTodoOverdue(todo) }">
                    {{ todo.status === 'done' ? '已完成' : (todo.due_at ? formatDateTime(todo.due_at) : (todo.is_ai_generated ? 'AI 提取' : '手动添加')) }}
                  </span>
                </div>
              </div>
            </article>

            <div v-if="events.length < eventsTotal" class="load-more-row">
              <button
                class="btn-secondary"
                :disabled="loadingEvents"
                @click="loadEvents(eventsPage + 1, true)"
              >
                {{ loadingEvents ? '加载中...' : `加载更多（剩余 ${eventsTotal - events.length} 条）` }}
              </button>
            </div>
          </template>
        </section>

        <!-- Tab 2: 待办清单 -->
        <section v-else-if="activeTab === 'todos'" class="todo-board">
          <!-- 快速新增待办 -->
          <form class="quick-todo-form" @submit.prevent="createQuickTodo">
            <input
              v-model="quickTodoTitle"
              type="text"
              class="input quick-title-input"
              maxlength="255"
              placeholder="在此事件簿下快速新增一条待办，按回车提交..."
              required
            >
            <select v-model="quickTodoPriority" class="select quick-select" aria-label="优先级">
              <option value="high">高优先</option>
              <option value="medium">中优先</option>
              <option value="low">低优先</option>
            </select>
            <input
              v-model="quickTodoDueLocal"
              type="datetime-local"
              class="input quick-date"
              aria-label="截止时间"
            >
            <button type="submit" class="btn-primary" :disabled="creatingTodo || !quickTodoTitle.trim()">
              {{ creatingTodo ? '添加中...' : '+ 新增待办' }}
            </button>
          </form>

          <div v-if="loadingTodos && !todos.length" class="state-box">
            正在加载待办清单...
          </div>

          <div v-else-if="!todos.length" class="empty-card">
            <p class="empty-title">
              {{ selectedTagIds.length || searchQuery ? '当前筛选条件下暂无待办' : '该事件簿暂无待办事项' }}
            </p>
            <p class="empty-desc">
              可通过上方输入框直接新建文字待办，或上传图片让 AI 自动提取待办。
            </p>
          </div>

          <div v-else class="board-todo-list">
            <div
              v-for="todo in todos"
              :key="todo.id"
              class="board-todo-row"
              :class="{ done: todo.status === 'done' }"
            >
              <div class="board-todo-main">
                <button
                  type="button"
                  class="chk-btn"
                  :aria-label="todo.status === 'done' ? '标记未完成' : '标记已完成'"
                  @click="toggleTodoDone(todo)"
                >
                  <span class="chk">{{ todo.status === 'done' ? '✓' : '' }}</span>
                </button>
                <div class="board-todo-text">
                  <div class="board-todo-title" :class="{ 'line-through': todo.status === 'done' }">
                    {{ todo.title }}
                  </div>
                  <div v-if="todo.description" class="board-todo-desc">{{ todo.description }}</div>
                </div>
              </div>

              <div class="board-todo-controls">
                <NuxtLink
                  v-if="todo.event_id"
                  :to="`/events/${todo.event_id}`"
                  class="source-link"
                  :title="todo.event_title || '查看来源事件'"
                >
                  <img
                    v-if="todo.event_thumb_url"
                    :src="resolveAssetUrl(todo.event_thumb_url)"
                    alt="来源原图"
                    class="source-thumb"
                  >
                  <span>溯源</span>
                </NuxtLink>

                <select
                  class="select control-select"
                  :value="todo.status"
                  aria-label="状态"
                  @change="updateTodoInline(todo, { status: ($event.target as HTMLSelectElement).value as TodoStatus })"
                >
                  <option value="pending">待处理</option>
                  <option value="in_progress">进行中</option>
                  <option value="done">已完成</option>
                  <option value="archived">已归档</option>
                </select>

                <select
                  class="select control-select"
                  :value="todo.priority"
                  aria-label="优先级"
                  @change="updateTodoInline(todo, { priority: ($event.target as HTMLSelectElement).value as TodoPriority })"
                >
                  <option value="high">高</option>
                  <option value="medium">中</option>
                  <option value="low">低</option>
                </select>

                <input
                  type="datetime-local"
                  class="input control-date"
                  :class="{ urgent: isTodoOverdue(todo) }"
                  :value="toDatetimeLocal(todo.due_at)"
                  aria-label="截止时间"
                  @change="handleTodoDueChange(todo, ($event.target as HTMLInputElement).value)"
                >

                <button
                  type="button"
                  class="btn-text danger"
                  @click="deleteTodoItem(todo)"
                >
                  删除
                </button>
              </div>
            </div>
          </div>
        </section>

        <!-- Tab 3: 事件簿下的笔记 -->
        <section v-else class="event-feed">
          <div v-if="loadingNotes && !bookNotes.length" class="state-box">
            正在加载笔记...
          </div>

          <div v-else-if="!bookNotes.length" class="empty-card">
            <p class="empty-title">
              {{ selectedTagIds.length || searchQuery ? '没有符合筛选条件的笔记' : '该事件簿还没有笔记' }}
            </p>
            <p class="empty-desc">
              可在事件流卡片上点击「转化为笔记」将事件与待办一键沉淀到这里，或直接新建笔记。
            </p>
            <div class="empty-actions">
              <button
                type="button"
                class="btn-primary"
                @click="openComposer({ bookId, entryType: 'note' })"
              >
                + 新建笔记
              </button>
              <NuxtLink to="/notes" class="btn-secondary">
                查看全部笔记汇总
              </NuxtLink>
            </div>
          </div>

          <template v-else>
            <article v-for="noteEv in bookNotes" :key="noteEv.id" class="event-block">
              <div class="event-top">
                <div class="event-head-main">
                  <NuxtLink :to="`/events/${noteEv.id}`" class="event-title">
                    {{ eventDisplayTitle(noteEv) }}
                  </NuxtLink>
                  <div class="event-meta">
                    <span>{{ formatDateTime(noteEv.converted_to_note_at || noteEv.created_at) }}</span>
                    <span>·</span>
                    <span class="mode-pill success">笔记</span>
                    <span
                      v-for="tag in noteEv.tags"
                      :key="tag.id"
                      class="meta-tag"
                      :style="{ color: tag.color || 'var(--accent-blue)' }"
                    >
                      #{{ tag.name }}
                    </span>
                  </div>
                </div>

                <div class="event-actions">
                  <NuxtLink :to="`/events/${noteEv.id}`" class="btn-secondary btn-sm">
                    打开
                  </NuxtLink>
                  <button
                    type="button"
                    class="btn-text danger"
                    @click="openDeleteEventModal(noteEv)"
                  >
                    删除
                  </button>
                </div>
              </div>

              <div v-if="noteEv.images.length" class="photo-row">
                <button
                  v-for="(img, idx) in noteEv.images"
                  :key="img.id"
                  type="button"
                  class="photo-thumb"
                  @click="openLightbox(noteEv.images, idx)"
                >
                  <img
                    :src="resolveAssetUrl(img.thumb_url || img.original_url)"
                    :alt="img.original_filename || `图片 ${idx + 1}`"
                    loading="lazy"
                  >
                </button>
              </div>

              <EventAudioList v-if="noteEv.audios && noteEv.audios.length > 0" :audios="noteEv.audios" :compact="true" />

              <div v-if="eventListBrief(noteEv)" class="brief-text">
                {{ eventListBrief(noteEv) }}
              </div>
              <div v-else-if="noteEv.note" class="note-md-box">
                <MarkdownView :content="noteEv.note" :compact="true" />
              </div>
            </article>
          </template>
        </section>
      </template>
    </div>

    <!-- 复用灯箱：查看高清原图 -->
    <ImageLightbox
      v-model:open="lightboxOpen"
      :images="lightboxImages"
      :initial-index="lightboxIndex"
    />

    <!-- 弹窗：删除自定义事件簿 -->
    <Teleport to="body">
      <div v-if="showDeleteBookModal && book" class="modal-mask" @click.self="showDeleteBookModal = false">
        <div class="modal-panel">
          <div class="modal-head">
            <h3 class="modal-title">删除事件簿「{{ book.name }}」</h3>
            <button class="btn-text" @click="showDeleteBookModal = false">关闭</button>
          </div>
          <p class="modal-desc">
            该事件簿当前包含 <strong>{{ book.event_count }}</strong> 条事件和 <strong>{{ book.pending_todo_count }}</strong> 项未完成待办，请选择处理方式：
          </p>

          <div class="strategy-stack">
            <label class="strategy-option" :class="{ selected: deleteStrategy === 'move_to_default' }">
              <input v-model="deleteStrategy" type="radio" value="move_to_default">
              <div>
                <div class="strategy-title">将事件迁回默认事件簿（推荐）</div>
                <div class="strategy-desc">保留全部原图、总结与待办，并自动在默认事件簿中同步同名标签。</div>
              </div>
            </label>

            <label class="strategy-option danger" :class="{ selected: deleteStrategy === 'cascade_delete' }">
              <input v-model="deleteStrategy" type="radio" value="cascade_delete">
              <div>
                <div class="strategy-title">连同内容彻底删除</div>
                <div class="strategy-desc">永久删除该事件簿下全部事件、原图文件、标签与待办，不可恢复。</div>
              </div>
            </label>
          </div>

          <div class="modal-foot">
            <button class="btn-secondary" :disabled="deletingBook" @click="showDeleteBookModal = false">
              取消
            </button>
            <button
              class="btn-danger"
              :disabled="deletingBook"
              @click="confirmDeleteBook"
            >
              {{ deletingBook ? '处理中...' : (deleteStrategy === 'cascade_delete' ? '确认彻底删除' : '迁移并删除事件簿') }}
            </button>
          </div>
        </div>
      </div>
    </Teleport>

    <!-- 弹窗：管理事件簿标签 -->
    <Teleport to="body">
      <div v-if="showTagModal && book" class="modal-mask" @click.self="showTagModal = false">
        <div class="modal-panel modal-lg">
          <div class="modal-head">
            <h3 class="modal-title">管理标签 · {{ book.name }}</h3>
            <button class="btn-text" @click="showTagModal = false">关闭</button>
          </div>

          <form class="tag-create-form" @submit.prevent="createBookTag">
            <input
              v-model="newTagName"
              type="text"
              maxlength="32"
              class="input"
              placeholder="输入新标签名称（如：会议纪要、发票报销）"
              required
            >
            <div class="color-dots">
              <button
                v-for="c in TAG_COLORS"
                :key="c"
                type="button"
                class="color-dot"
                :class="{ active: newTagColor === c }"
                :style="{ background: c }"
                @click="newTagColor = c"
              />
            </div>
            <button type="submit" class="btn-primary btn-sm" :disabled="creatingTag || !newTagName.trim()">
              {{ creatingTag ? '添加中...' : '新增标签' }}
            </button>
          </form>

          <div v-if="!book.tags.length" class="state-box-sm">
            暂无标签，可在上方手动新建或等待大模型分析自动沉淀
          </div>

          <div v-else class="tag-manage-list">
            <div v-for="tag in book.tags" :key="tag.id" class="tag-manage-row">
              <template v-if="editingTagId === tag.id">
                <div class="tag-edit-inline">
                  <input v-model="editTagName" class="input input-sm" maxlength="32">
                  <div class="color-dots">
                    <button
                      v-for="c in TAG_COLORS"
                      :key="c"
                      type="button"
                      class="color-dot"
                      :class="{ active: editTagColor === c }"
                      :style="{ background: c }"
                      @click="editTagColor = c"
                    />
                  </div>
                </div>
                <div class="tag-row-actions">
                  <button
                    class="btn-primary btn-sm"
                    :disabled="savingTagId === tag.id"
                    @click="saveEditTag(tag)"
                  >
                    保存
                  </button>
                  <button class="btn-text" @click="editingTagId = null">取消</button>
                </div>
              </template>

              <template v-else>
                <div class="tag-info-left">
                  <span class="tag-dot" :style="{ background: tag.color || '#2563EB' }" />
                  <span class="tag-name-text"># {{ tag.name }}</span>
                  <span v-if="tag.is_ai_created" class="ai-tag-badge">AI</span>
                  <span class="tag-event-num">{{ tag.event_count }} 条事件</span>
                </div>
                <div class="tag-row-actions">
                  <button class="btn-text" @click="startEditTag(tag)">重命名/改色</button>
                  <button class="btn-text danger" @click="deleteBookTag(tag)">删除</button>
                </div>
              </template>
            </div>
          </div>
        </div>
      </div>
      <!-- 删除事件确认弹窗 -->
      <div v-if="pendingDeleteEvent" class="modal-mask" @click.self="pendingDeleteEvent = null">
        <div class="modal-panel">
          <div class="modal-head">
            <h3 class="modal-title">删除事件「{{ eventDisplayTitle(pendingDeleteEvent) }}」</h3>
            <button type="button" class="btn-text" @click="pendingDeleteEvent = null">关闭</button>
          </div>
          <p class="modal-desc">
            删除后，该事件关联的原始图片与音频将一并从存储清理且不可恢复。
          </p>
          <label v-if="pendingDeleteEvent.todos.length > 0" class="delete-checkbox-row">
            <input v-model="deleteEventTodos" type="checkbox">
            <span>同时删除关联的 {{ pendingDeleteEvent.todos.length }} 条待办事项</span>
          </label>
          <div class="modal-foot">
            <button type="button" class="btn-secondary" @click="pendingDeleteEvent = null">
              取消
            </button>
            <button
              type="button"
              class="btn-danger"
              :disabled="deletingEvent"
              @click="confirmDeleteEvent"
            >
              {{ deletingEvent ? '删除中...' : '确认删除' }}
            </button>
          </div>
        </div>
      </div>
    </Teleport>
  </AppShell>
</template>

<style scoped>
.book-page {
  padding: 24px 28px 36px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  max-width: 1120px;
  margin: 0 auto;
}

.book-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--line);
  flex-wrap: wrap;
}

.book-head-left {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
  flex: 1;
}

.book-cover {
  width: 50px;
  height: 50px;
  border-radius: 12px;
  flex-shrink: 0;
  color: #ffffff;
  font-weight: 600;
  font-size: 19px;
  display: grid;
  place-items: center;
  overflow: hidden;
  border: 1px solid var(--line);
}

.book-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.book-title-wrap {
  min-width: 0;
}

.book-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.book-title {
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink-1);
  line-height: 1.25;
  margin: 0;
}

.default-pill {
  font-size: 11px;
  font-weight: 500;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--bg-subtle);
  border: 1px solid var(--line-strong);
  color: var(--ink-2);
}

.book-desc {
  font-size: 12.5px;
  color: var(--ink-2);
  margin: 4px 0 0;
}

.book-stats {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  color: var(--ink-3);
  margin-top: 4px;
}

.book-stat-link {
  border: none;
  background: transparent;
  padding: 0;
  color: var(--accent-blue);
  font-size: inherit;
  cursor: pointer;
}

.book-stat-link:hover {
  text-decoration: underline;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.tag-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.tag-btn {
  appearance: none;
  border: 1px solid transparent;
  background: var(--bg-subtle);
  color: var(--ink-2);
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 12px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  transition: background 0.12s ease, color 0.12s ease, border-color 0.12s ease;
}

.tag-btn:hover {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.tag-btn.active {
  background: var(--accent-blue-soft);
  border-color: var(--accent-blue);
  color: var(--accent-blue);
  font-weight: 500;
}

.tag-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}

.tag-count {
  font-size: 10.5px;
  color: var(--ink-3);
  font-family: var(--mono, ui-monospace, monospace);
}

.tag-btn.active .tag-count {
  color: var(--accent-blue);
}

.tag-manage-btn {
  appearance: none;
  border: 1px dashed var(--line-strong);
  background: transparent;
  color: var(--ink-3);
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  cursor: pointer;
}

.tag-manage-btn:hover {
  color: var(--ink-1);
  border-color: var(--ink-3);
}

.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.search-input {
  width: 210px;
  border: 1px solid var(--line-strong);
  border-radius: 8px;
  padding: 5px 10px;
  font-size: 12px;
  color: var(--ink-1);
  background: var(--bg-subtle);
  outline: none;
}

.search-input:focus {
  border-color: var(--accent-blue);
  box-shadow: 0 0 0 3px var(--accent-blue-soft);
}

.seg {
  display: inline-flex;
  background: var(--bg-subtle);
  padding: 2px;
  border-radius: 8px;
  border: 1px solid var(--line);
}

.seg button {
  appearance: none;
  border: none;
  background: transparent;
  color: var(--ink-3);
  padding: 5px 11px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
}

.seg button.active {
  background: var(--bg-surface);
  color: var(--ink-1);
  box-shadow: var(--shadow-pill, 0 1px 3px rgba(0, 0, 0, 0.1));
}

/* 事件流（独立卡片清晰分界） */
.event-feed {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.event-block {
  padding: 18px 20px;
  border-radius: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.04);
  display: flex;
  flex-direction: column;
  gap: 12px;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.event-block:hover {
  border-color: var(--line-strong);
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.06);
}

.event-block.is-archived {
  background: var(--bg-subtle);
  opacity: 0.92;
}

.event-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.event-head-main {
  min-width: 0;
}

.event-title {
  font-size: 15.5px;
  font-weight: 600;
  color: var(--ink-1);
  letter-spacing: -0.01em;
  display: inline-block;
}

.event-title:hover {
  color: var(--accent-blue);
}

.event-meta {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  margin-top: 4px;
  font-size: 11.5px;
  color: var(--ink-3);
}

.mode-pill {
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--bg-hover);
  color: var(--ink-2);
}

.mode-pill.ai {
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.mode-pill.pending,
.mode-pill.processing {
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.mode-pill.failed {
  background: color-mix(in srgb, var(--red) 12%, transparent);
  color: var(--red);
}

.provider-hint {
  font-size: 11px;
  color: var(--ink-3);
}

.meta-tag {
  font-weight: 500;
}

.event-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.photo-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.photo-thumb {
  appearance: none;
  padding: 0;
  width: 118px;
  height: 82px;
  border-radius: 9px;
  overflow: hidden;
  border: 1px solid var(--line);
  background: var(--bg-subtle);
  cursor: pointer;
  transition: transform 0.14s ease, border-color 0.14s ease;
}

.photo-thumb:hover {
  transform: translateY(-1px);
  border-color: var(--line-strong);
}

.photo-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.note-md-box {
  padding: 2px 0 2px 11px;
  border-left: 2px solid var(--line-strong);
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.note-md-label {
  font-size: 11px;
  font-weight: 500;
  color: var(--ink-3);
}

.ai-error-box {
  padding: 8px 11px;
  border-radius: 8px;
  background: color-mix(in srgb, var(--red) 10%, transparent);
  color: var(--red);
  font-size: 12px;
}

.todo-list {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.todo-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 6px 8px;
  margin: 0 -8px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.12s ease;
}

.todo-item:hover {
  background: var(--bg-hover);
}

.todo-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.chk {
  width: 16px;
  height: 16px;
  border-radius: 5px;
  border: 1.5px solid var(--line-strong);
  display: grid;
  place-items: center;
  font-size: 10px;
  color: var(--btn-ink);
  flex-shrink: 0;
}

.todo-item.done .chk,
.board-todo-row.done .chk {
  background: var(--btn-bg);
  border-color: var(--btn-bg);
}

.todo-item.done .todo-name {
  color: var(--ink-3);
  text-decoration: line-through;
}

.priority-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}

.priority-dot.p-high {
  background: var(--red);
}

.priority-dot.p-medium {
  background: var(--accent-blue);
}

.priority-dot.p-low {
  background: var(--ink-3);
}

.todo-name {
  font-size: 13px;
  color: var(--ink-1);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.todo-due {
  font-size: 11.5px;
  color: var(--ink-3);
  white-space: nowrap;
  flex-shrink: 0;
}

.todo-due.urgent {
  color: var(--red);
  font-weight: 500;
}

.load-more-row {
  display: flex;
  justify-content: center;
  padding-top: 14px;
}

/* 待办清单 Tab */
.todo-board {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.quick-todo-form {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
}

.quick-title-input {
  flex: 1;
  min-width: 200px;
}

.quick-select {
  width: 96px;
}

.quick-date {
  width: 175px;
}

.board-todo-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.board-todo-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  flex-wrap: wrap;
}

.board-todo-main {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  min-width: 220px;
  flex: 1;
}

.chk-btn {
  appearance: none;
  border: none;
  background: transparent;
  padding: 2px 0 0;
  cursor: pointer;
}

.board-todo-text {
  min-width: 0;
}

.board-todo-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-1);
}

.board-todo-title.line-through {
  color: var(--ink-3);
  text-decoration: line-through;
}

.board-todo-desc {
  font-size: 11.5px;
  color: var(--ink-3);
  margin-top: 2px;
}

.board-todo-controls {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.source-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 8px;
  border-radius: 7px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  font-size: 11.5px;
  color: var(--accent-blue);
}

.source-link:hover {
  background: var(--accent-blue-soft);
}

.source-thumb {
  width: 20px;
  height: 20px;
  border-radius: 4px;
  object-fit: cover;
}

.control-select {
  width: auto;
  padding: 4px 8px;
  font-size: 11.5px;
}

.control-date {
  width: 168px;
  padding: 4px 8px;
  font-size: 11.5px;
}

.control-date.urgent {
  border-color: var(--red);
  color: var(--red);
}

/* 空态 / 加载态 */
.state-box {
  padding: 48px 16px;
  text-align: center;
  color: var(--ink-3);
  font-size: 13px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.state-box-sm {
  padding: 20px 10px;
  text-align: center;
  color: var(--ink-3);
  font-size: 12px;
}

.empty-card {
  padding: 40px 20px;
  text-align: center;
  border: 1px dashed var(--line-strong);
  border-radius: 12px;
  background: var(--bg-subtle);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.empty-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 0;
}

.empty-desc {
  font-size: 12px;
  color: var(--ink-3);
  max-width: 440px;
  margin: 0;
}

.empty-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

/* 弹窗 */
.modal-mask {
  position: fixed;
  inset: 0;
  z-index: 70;
  background: rgba(0, 0, 0, 0.5);
  display: grid;
  place-items: center;
  padding: 16px;
}

.modal-panel {
  width: 100%;
  max-width: 480px;
  max-height: 88vh;
  overflow-y: auto;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: 14px;
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.modal-lg {
  max-width: 560px;
}

.modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.modal-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 0;
}

.modal-desc {
  font-size: 12.5px;
  color: var(--ink-2);
  margin: 0;
}

.modal-foot {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}

.delete-checkbox-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  color: var(--ink-1);
  cursor: pointer;
}

.strategy-stack {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.strategy-option {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px;
  border-radius: 10px;
  border: 1.5px solid var(--line);
  background: var(--bg-subtle);
  cursor: pointer;
}

.strategy-option.selected {
  border-color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.strategy-option.danger.selected {
  border-color: var(--red);
  background: color-mix(in srgb, var(--red) 10%, transparent);
}

.strategy-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.strategy-desc {
  font-size: 11.5px;
  color: var(--ink-3);
  margin-top: 2px;
}

/* 标签管理弹窗 */
.tag-create-form {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.tag-create-form .input {
  flex: 1;
  min-width: 180px;
}

.color-dots {
  display: flex;
  align-items: center;
  gap: 5px;
}

.color-dot {
  appearance: none;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
}

.color-dot.active {
  border-color: var(--ink-1);
  transform: scale(1.1);
}

.tag-manage-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.tag-manage-row {
  padding: 9px 12px;
  border-radius: 9px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.tag-info-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tag-name-text {
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-1);
}

.ai-tag-badge {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.tag-event-num {
  font-size: 11.5px;
  color: var(--ink-3);
}

.tag-edit-inline {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  flex-wrap: wrap;
}

.tag-row-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

/* 通用表单/按钮 */
.input,
.select {
  border: 1px solid var(--line-strong);
  border-radius: 8px;
  padding: 7px 10px;
  font-size: 12.5px;
  color: var(--ink-1);
  background: var(--bg-subtle);
  outline: none;
}

.input-sm {
  padding: 5px 8px;
  font-size: 12px;
  min-width: 140px;
}

.input:focus,
.select:focus {
  border-color: var(--accent-blue);
  box-shadow: 0 0 0 3px var(--accent-blue-soft);
}

.btn-danger-outline {
  color: var(--red);
  border-color: color-mix(in srgb, var(--red) 35%, transparent);
}

.btn-danger {
  appearance: none;
  border: none;
  background: var(--red);
  color: #ffffff;
  padding: 7px 14px;
  border-radius: 8px;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
}

.btn-danger:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.btn-text.accent {
  color: var(--accent-blue);
}

.btn-text.danger {
  color: var(--red);
}

@media (max-width: 768px) {
  .book-page {
    padding: 2px 0 16px;
    gap: 14px;
  }

  .book-header {
    gap: 12px;
    padding-bottom: 14px;
  }

  .header-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .header-actions > button {
    flex: 1 1 auto;
  }

  .tag-bar {
    width: 100%;
    flex-wrap: nowrap;
    overflow-x: auto;
    padding-bottom: 2px;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
  }

  .tag-bar::-webkit-scrollbar {
    display: none;
  }

  .toolbar-right {
    width: 100%;
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }

  .search-input {
    width: 100%;
    flex: 1 1 100%;
  }

  .toolbar-right .seg {
    flex: 1 1 auto;
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .toolbar-right .seg.book-view-seg {
    grid-template-columns: repeat(3, 1fr);
  }

  .event-actions {
    width: 100%;
    justify-content: flex-end;
    padding-top: 6px;
    border-top: 1px dashed var(--line);
    flex-wrap: wrap;
  }

  .photo-thumb {
    width: calc((100% - 16px) / 3);
    max-width: 116px;
    height: 76px;
  }

  .todo-name {
    white-space: normal;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }

  .quick-todo-form {
    flex-direction: column;
    align-items: stretch;
  }

  .quick-title-input,
  .quick-select,
  .quick-date {
    width: 100%;
    min-width: 0;
  }

  .board-todo-row {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .board-todo-controls {
    width: 100%;
    justify-content: flex-end;
  }

  .control-date {
    flex: 1;
    width: auto;
  }

  .modal-mask {
    padding: 0;
    align-items: flex-end;
  }

  .modal-panel,
  .modal-lg {
    max-width: 100%;
    max-height: 92dvh;
    border-radius: 18px 18px 0 0;
    border-bottom: none;
    padding: 18px 16px calc(18px + env(safe-area-inset-bottom, 0px));
  }
}
</style>
