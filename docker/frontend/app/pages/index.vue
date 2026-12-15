<template>
  <AppShell
    ref="shellRef"
    :active-view="activeView"
    :view-counts="viewCounts"
    @select-view="selectView"
    @event-created="handleEventCreated"
    @book-saved="handleBookSaved"
  >
    <template #default="{ openComposer }">
      <div class="workspace-wrap">
        <!-- 顶部视图标题与操作 -->
        <header class="book-header">
          <div class="book-head-left">
            <div>
              <h1 class="book-title">{{ currentViewMeta.title }}</h1>
              <p class="book-desc">{{ currentViewMeta.desc }}</p>
            </div>
          </div>

          <div class="header-actions">
            <span class="paste-tip">Ctrl+V 粘贴截图</span>
            <button type="button" class="btn-primary" @click="openComposer()">
              + 记录新事件
            </button>
          </div>
        </header>

        <!-- 一行式快速新增文字待办 -->
        <form class="quick-todo-bar" @submit.prevent="handleQuickAddTodo">
          <select v-model="quickTodo.bookId" class="select quick-book-select" aria-label="选择事件簿">
            <option v-for="book in books" :key="book.id" :value="book.id">
              {{ book.name }}
            </option>
          </select>

          <input
            v-model="quickTodo.title"
            type="text"
            maxlength="255"
            class="input quick-title-input"
            placeholder="快速新增待办事项，按回车键立即保存..."
          />

          <select v-model="quickTodo.priority" class="select quick-priority-select" aria-label="优先级">
            <option value="high">高优先级</option>
            <option value="medium">中优先级</option>
            <option value="low">低优先级</option>
          </select>

          <button
            type="submit"
            class="btn-secondary"
            :disabled="quickSubmitting || !quickTodo.title.trim()"
          >
            <span v-if="quickSubmitting" class="spinner" />
            <span>添加待办</span>
          </button>
        </form>

        <!-- 视图 A & B：今日待办 / 即将到期 -->
        <section v-if="activeView !== 'all'" class="workspace-section">
          <div class="filter-bar">
            <div class="seg">
              <button
                type="button"
                :class="{ active: todoStatusFilter === 'pending' }"
                @click="todoStatusFilter = 'pending'"
              >
                待处理
              </button>
              <button
                type="button"
                :class="{ active: todoStatusFilter === 'all' }"
                @click="todoStatusFilter = 'all'"
              >
                全部
              </button>
              <button
                type="button"
                :class="{ active: todoStatusFilter === 'done' }"
                @click="todoStatusFilter = 'done'"
              >
                已完成
              </button>
            </div>

            <div class="search-wrap">
              <input
                v-model="searchQuery"
                type="search"
                class="input search-input"
                placeholder="搜索待办标题或描述..."
              />
            </div>
          </div>

          <div v-if="loadingTodos" class="empty-state">
            <span class="spinner" />
            <span class="empty-state-desc">正在加载待办列表...</span>
          </div>

          <div v-else-if="filteredTodos.length === 0" class="empty-state">
            <div class="empty-state-title">
              {{ activeView === 'todos' ? '暂无待办事项' : (activeView === 'today' ? '今天暂无到期事项' : '近期暂无到期事项') }}
            </div>
            <div class="empty-state-desc">
              可以在上方直接输入新增文字待办，或按 Ctrl+V 粘贴截图由大模型自动提取待办
            </div>
            <button type="button" class="btn-secondary btn-sm" @click="openComposer()">
              + 上传图片记录事件
            </button>
          </div>

          <div v-else class="todo-list todo-board-list">
            <div
              v-for="todo in filteredTodos"
              :key="todo.id"
              class="todo-item workspace-todo-row"
              :class="{ done: todo.status === 'done' }"
            >
              <div class="todo-left">
                <button
                  type="button"
                  class="chk"
                  :aria-label="todo.status === 'done' ? '标为未完成' : '标为已完成'"
                  @click="toggleTodo(todo)"
                >
                  {{ todo.status === 'done' ? '✓' : '' }}
                </button>

                <span class="priority-dot" :class="todo.priority" :title="priorityLabel(todo.priority)" />

                <div class="todo-main-info">
                  <div class="todo-name" :title="todo.title">{{ todo.title }}</div>
                  <div class="todo-sub-meta">
                    <NuxtLink
                      v-if="todo.book_id"
                      :to="`/books/${todo.book_id}`"
                      class="todo-book-link"
                    >
                      {{ todo.book_name || getBookName(todo.book_id) }}
                    </NuxtLink>
                    <span v-if="todo.is_ai_generated" class="mode-pill ai">AI 提取</span>
                    <NuxtLink
                      v-if="todo.event_id"
                      :to="`/events/${todo.event_id}`"
                      class="todo-source-link"
                    >
                      溯源：{{ todo.event_title || '查看原事件' }}
                    </NuxtLink>
                  </div>
                </div>
              </div>

              <div class="todo-right-actions">
                <button
                  v-if="todo.event_thumb_url"
                  type="button"
                  class="todo-mini-thumb"
                  title="查看来源原图"
                  @click="openTodoEventLightbox(todo)"
                >
                  <img :src="resolveAssetUrl(todo.event_thumb_url)" alt="来源缩略图" />
                </button>

                <span
                  v-if="todo.due_at"
                  class="todo-due"
                  :class="{ urgent: isOverdueOrToday(todo.due_at) && todo.status !== 'done' }"
                >
                  {{ formatDueDate(todo.due_at) }}
                </span>

                <NuxtLink
                  v-if="todo.event_id"
                  :to="`/events/${todo.event_id}`"
                  class="btn-text btn-sm"
                >
                  原事件
                </NuxtLink>

                <button
                  type="button"
                  class="btn-text btn-sm danger row-delete-btn"
                  title="删除待办"
                  @click="deleteTodo(todo)"
                >
                  删除
                </button>
              </div>
            </div>
          </div>
        </section>

        <!-- 视图 C：全部事件流 -->
        <section v-else class="workspace-section">
          <div class="filter-bar">
            <div class="tag-list">
              <div class="seg" style="margin-right: 4px;">
                <button
                  type="button"
                  :class="{ active: eventArchiveFilter === 'active' }"
                  @click="changeArchiveFilter('active')"
                >
                  进行中
                </button>
                <button
                  type="button"
                  :class="{ active: eventArchiveFilter === 'archived' }"
                  @click="changeArchiveFilter('archived')"
                >
                  已归档
                </button>
              </div>
              <button
                v-for="chip in AI_FILTER_OPTIONS"
                :key="chip.value"
                type="button"
                class="tag-btn"
                :class="{ active: eventAiFilter === chip.value }"
                @click="changeEventFilter(chip.value)"
              >
                {{ chip.label }}
              </button>
            </div>

            <div class="search-wrap">
              <input
                v-model="eventSearch"
                type="search"
                class="input search-input"
                placeholder="搜索事件标题、简介或总结..."
                @keydown.enter.prevent="loadEvents(1)"
              />
            </div>
          </div>

          <div v-if="loadingEvents && events.length === 0" class="empty-state">
            <span class="spinner" />
            <span class="empty-state-desc">正在加载事件流...</span>
          </div>

          <div v-else-if="events.length === 0" class="empty-state">
            <div class="empty-state-title">还没有记录任何事件</div>
            <div class="empty-state-desc">
              上传聊天截图、白板照片或会议纪要，支持大模型自动分析提取待办或原样归档
            </div>
            <button type="button" class="btn-primary btn-sm" @click="openComposer()">
              + 记录第一条事件
            </button>
          </div>

          <div v-else class="event-feed">
            <article v-for="ev in events" :key="ev.id" class="event-block" :class="{ 'is-archived': ev.is_archived }">
              <div class="event-top">
                <div class="event-title-wrap">
                  <NuxtLink :to="`/events/${ev.id}`" class="event-title event-title-link">
                    {{ getEventDisplayTitle(ev) }}
                  </NuxtLink>
                  <div class="event-meta">
                    <span>{{ formatRelativeTime(ev.created_at) }}</span>
                    <span>·</span>
                    <NuxtLink :to="`/books/${ev.book_id}`" class="meta-book-link">
                      {{ ev.book_name || getBookName(ev.book_id) }}
                    </NuxtLink>
                    <span v-if="ev.is_archived" class="mode-pill success">已搞定</span>
                    <span class="mode-pill" :class="aiStatusPillClass(ev)">
                      <span
                        v-if="ev.ai_status === 'processing' || ev.ai_status === 'pending'"
                        class="spinner mini-spinner"
                      />
                      {{ aiStatusText(ev) }}
                    </span>
                    <span v-for="tag in ev.tags" :key="tag.id" class="meta-tag">
                      #{{ tag.name }}
                    </span>
                  </div>
                </div>

                <div class="event-top-actions">
                  <button
                    type="button"
                    class="btn-secondary btn-sm"
                    :disabled="archivingIds.has(ev.id)"
                    @click="toggleEventArchive(ev)"
                  >
                    {{ ev.is_archived ? '取消归档' : '✓ 搞定' }}
                  </button>
                  <button
                    type="button"
                    class="btn-secondary btn-sm"
                    :disabled="convertingIds.has(ev.id)"
                    @click="convertEventToNote(ev)"
                  >
                    {{ convertingIds.has(ev.id) ? '转化中...' : '转化为笔记' }}
                  </button>
                  <button
                    v-if="!ev.is_archived && (ev.ai_status === 'none' || ev.ai_status === 'failed')"
                    type="button"
                    class="btn-text accent"
                    :disabled="analyzingIds.has(ev.id)"
                    @click="triggerEventAnalyze(ev)"
                  >
                    {{ analyzingIds.has(ev.id) ? '提交中...' : '补跑 AI' }}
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

              <!-- 多图缩略图横排 -->
              <div v-if="ev.images.length > 0" class="photo-row">
                <button
                  v-for="(img, idx) in ev.images"
                  :key="img.id"
                  type="button"
                  class="photo-thumb"
                  @click="openLightbox(ev.images, idx)"
                >
                  <img :src="resolveAssetUrl(img.thumb_url)" :alt="img.original_filename || '事件图片'" />
                </button>
              </div>

              <!-- 音频附件列表 -->
              <EventAudioList v-if="ev.audios && ev.audios.length > 0" :audios="ev.audios" :compact="true" />

              <!-- 列表项正文：有 AI 总结展示简洁摘要，原样保存/无总结展示正文内容（支持 Markdown） -->
              <div v-if="getEventListBrief(ev)" class="brief-text">
                {{ getEventListBrief(ev) }}
              </div>
              <div v-else-if="ev.note" class="summary-card muted">
                <MarkdownView :content="ev.note" :compact="true" />
              </div>
              <div v-if="ev.ai_status === 'failed' && ev.ai_error" class="ai-error-note">
                AI 解析失败：{{ ev.ai_error }}
              </div>

              <!-- 关联待办列表 -->
              <div v-if="ev.todos.length > 0" class="todo-list">
                <div
                  v-for="todo in ev.todos"
                  :key="todo.id"
                  class="todo-item"
                  :class="{ done: todo.status === 'done' }"
                >
                  <div class="todo-left">
                    <button
                      type="button"
                      class="chk"
                      @click="toggleTodo(todo, ev)"
                    >
                      {{ todo.status === 'done' ? '✓' : '' }}
                    </button>
                    <span class="priority-dot" :class="todo.priority" />
                    <span class="todo-name">{{ todo.title }}</span>
                  </div>
                  <span
                    v-if="todo.due_at"
                    class="todo-due"
                    :class="{ urgent: isOverdueOrToday(todo.due_at) && todo.status !== 'done' }"
                  >
                    {{ formatDueDate(todo.due_at) }}
                  </span>
                </div>
              </div>
            </article>

            <div v-if="events.length < eventsTotal" class="load-more-row">
              <button
                type="button"
                class="btn-secondary"
                :disabled="loadingEvents"
                @click="loadEvents(eventsPage + 1, true)"
              >
                <span v-if="loadingEvents" class="spinner" />
                <span>加载更多事件（已显示 {{ events.length }} / {{ eventsTotal }}）</span>
              </button>
            </div>
          </div>
        </section>
      </div>

      <!-- 原图灯箱 -->
      <ImageLightbox
        v-model:open="lightboxOpen"
        :images="lightboxImages"
        :initial-index="lightboxIndex"
      />

      <!-- 删除事件确认弹窗 -->
      <Teleport to="body">
        <div v-if="pendingDeleteEvent" class="modal-backdrop" @click.self="pendingDeleteEvent = null">
          <div class="modal-card modal-sm">
            <div class="modal-header">
              <h3 class="modal-title">删除事件「{{ getEventDisplayTitle(pendingDeleteEvent) }}」</h3>
              <button type="button" class="btn-text" @click="pendingDeleteEvent = null">关闭</button>
            </div>
            <div class="modal-body">
              <p class="delete-warn">
                删除后，该事件关联的原始图片与音频将一并从存储清理且不可恢复。
              </p>
              <label v-if="pendingDeleteEvent.todos.length > 0" class="delete-checkbox-row">
                <input v-model="deleteEventTodos" type="checkbox">
                <span>同时删除关联的 {{ pendingDeleteEvent.todos.length }} 条待办事项</span>
              </label>
            </div>
            <div class="modal-footer">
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
    </template>
  </AppShell>
</template>

<script setup lang="ts">
import type { LightboxImage } from '~/components/ImageLightbox.vue'
import type { ShellViewKey } from '~/components/AppShell.vue'
import type {
  EventBookItem,
  EventImageItem,
  EventItem,
  EventListResponse,
  EventStreamMessage,
  TodoItem,
  TodoListResponse,
  TodoPriority,
} from '~/types/api'

const VIEW_META: Record<ShellViewKey, { title: string; desc: string }> = {
  todos: {
    title: '全部待办',
    desc: '汇总所有待办事项（默认无截止日期，支持按需设置截止时间并点击溯源原事件）',
  },
  today: {
    title: '今日待办',
    desc: '聚焦今天需要推进与已到期的待办事项，随时点击溯源原事件图片',
  },
  upcoming: {
    title: '即将到期',
    desc: '提前规划未来数天即将截止的事项与 AI 自动提取的任务',
  },
  all: {
    title: '全部事件',
    desc: '按时间倒序汇总所有事件簿的图文记录、AI 总结与关联待办',
  },
}

const AI_FILTER_OPTIONS = [
  { value: 'all', label: '全部' },
  { value: 'completed', label: 'AI 已分析' },
  { value: 'processing', label: '分析中' },
  { value: 'none', label: '原样保存' },
  { value: 'failed', label: '分析失败' },
] as const

const route = useRoute()
const router = useRouter()
const { apiFetch, resolveAssetUrl } = useApi()
const { books, defaultBook, refreshBooks } = useAuth()
const { onEventStream } = useEventsStream()
const toast = useToast()

const shellRef = ref<{ openComposer: (opts?: { bookId?: string | null; files?: File[] }) => void } | null>(null)

const parseInitialView = (): ShellViewKey => {
  const q = route.query.view
  if (q === 'todos' || q === 'today' || q === 'upcoming' || q === 'all') return q
  return 'todos'
}

const activeView = ref<ShellViewKey>(parseInitialView())

const viewCounts = reactive<Partial<Record<ShellViewKey, number>>>({
  todos: undefined,
  today: undefined,
  upcoming: undefined,
  all: undefined,
})

// 待办状态
const todos = ref<TodoItem[]>([])
const loadingTodos = ref(false)
const todoStatusFilter = ref<'pending' | 'all' | 'done'>('pending')
const searchQuery = ref('')

// 事件流状态
const events = ref<EventItem[]>([])
const eventsTotal = ref(0)
const eventsPage = ref(1)
const loadingEvents = ref(false)
const eventAiFilter = ref<string>('all')
const eventArchiveFilter = ref<'active' | 'archived'>('active')
const eventSearch = ref('')
const analyzingIds = ref<Set<string>>(new Set())
const archivingIds = ref<Set<string>>(new Set())
const convertingIds = ref<Set<string>>(new Set())
const pendingDeleteEvent = ref<EventItem | null>(null)
const deleteEventTodos = ref(true)
const deletingEvent = ref(false)

// 快速新增文字待办
const quickTodo = reactive<{
  bookId: string
  title: string
  priority: TodoPriority
}>({
  bookId: '',
  title: '',
  priority: 'medium',
})
const quickSubmitting = ref(false)

// 灯箱
const lightboxOpen = ref(false)
const lightboxImages = ref<LightboxImage[]>([])
const lightboxIndex = ref(0)

const currentViewMeta = computed(() => VIEW_META[activeView.value])

watch(
  defaultBook,
  (book) => {
    if (book && !quickTodo.bookId) {
      quickTodo.bookId = book.id
    }
  },
  { immediate: true },
)

watch(
  () => route.query.view,
  (nextView) => {
    if (nextView === 'todos' || nextView === 'today' || nextView === 'upcoming' || nextView === 'all') {
      if (activeView.value !== nextView) {
        activeView.value = nextView
        refreshActiveView()
      }
    }
  },
)

const filteredTodos = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  return todos.value.filter((item) => {
    if (todoStatusFilter.value === 'pending' && item.status === 'done') return false
    if (todoStatusFilter.value === 'done' && item.status !== 'done') return false
    if (q) {
      const hay = `${item.title} ${item.description} ${item.book_name} ${item.event_title || ''}`.toLowerCase()
      if (!hay.includes(q)) return false
    }
    return true
  })
})

const getBookName = (bookId: string): string => {
  return books.value.find((b) => b.id === bookId)?.name || '默认事件簿'
}

const priorityLabel = (priority: TodoPriority): string => {
  if (priority === 'high') return '高优先级'
  if (priority === 'low') return '低优先级'
  return '中优先级'
}

const getEventDisplayTitle = (ev: EventItem): string => {
  if (ev.title?.trim()) return ev.title.trim()
  if (ev.note?.trim()) {
    const firstLine = ev.note.trim().split('\n')[0] || ''
    return firstLine.length > 36 ? `${firstLine.slice(0, 36)}…` : firstLine
  }
  return `事件记录 · ${formatRelativeTime(ev.created_at)}`
}

const getEventListBrief = (ev: EventItem): string => {
  if (ev.ai_brief?.trim()) return ev.ai_brief.trim()
  if (!ev.ai_summary?.trim()) return ''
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

const aiStatusText = (ev: EventItem): string => {
  switch (ev.ai_status) {
    case 'completed':
      return 'AI 已分析'
    case 'processing':
      return 'AI 分析中'
    case 'pending':
      return '排队分析中'
    case 'failed':
      return '分析失败'
    default:
      return '原样保存'
  }
}

const aiStatusPillClass = (ev: EventItem): string => {
  switch (ev.ai_status) {
    case 'completed':
      return 'ai'
    case 'processing':
    case 'pending':
      return 'warn'
    case 'failed':
      return 'danger'
    default:
      return ''
  }
}

const formatRelativeTime = (iso: string): string => {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  const now = new Date()
  const isSameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()

  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  if (isSameDay) return `今天 ${hh}:${mm}`

  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  if (
    date.getFullYear() === yesterday.getFullYear() &&
    date.getMonth() === yesterday.getMonth() &&
    date.getDate() === yesterday.getDate()
  ) {
    return `昨天 ${hh}:${mm}`
  }

  return `${date.getMonth() + 1}月${date.getDate()}日 ${hh}:${mm}`
}

const formatDueDate = (iso: string): string => {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  const now = new Date()
  const todayStart = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  const targetStart = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  const diffDays = Math.round((targetStart.getTime() - todayStart.getTime()) / 86400000)

  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  const timeStr = hh === '00' && mm === '00' ? '' : ` ${hh}:${mm}`

  if (diffDays < 0) return `已逾期 ${Math.abs(diffDays)} 天`
  if (diffDays === 0) return `今天${timeStr}`
  if (diffDays === 1) return `明天${timeStr}`
  return `${date.getMonth() + 1}月${date.getDate()}日${timeStr}`
}

const isOverdueOrToday = (iso: string): boolean => {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return false
  const now = new Date()
  const endOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 23, 59, 59, 999)
  return date.getTime() <= endOfToday.getTime()
}

const loadCounts = async () => {
  const [allTodosRes, todayRes, upcomingRes, eventsRes] = await Promise.allSettled([
    apiFetch<TodoListResponse>('/api/v1/todos', { query: { view: 'all' }, skipAuthRedirect: true }),
    apiFetch<TodoListResponse>('/api/v1/todos', { query: { view: 'today' }, skipAuthRedirect: true }),
    apiFetch<TodoListResponse>('/api/v1/todos', { query: { view: 'upcoming' }, skipAuthRedirect: true }),
    apiFetch<EventListResponse>('/api/v1/events', { query: { page: 1, page_size: 1 }, skipAuthRedirect: true }),
  ])
  if (allTodosRes.status === 'fulfilled') {
    viewCounts.todos = allTodosRes.value.items.filter((t) => t.status !== 'done').length
  }
  if (todayRes.status === 'fulfilled') {
    viewCounts.today = todayRes.value.items.filter((t) => t.status !== 'done').length
  }
  if (upcomingRes.status === 'fulfilled') {
    viewCounts.upcoming = upcomingRes.value.items.filter((t) => t.status !== 'done').length
  }
  if (eventsRes.status === 'fulfilled') {
    viewCounts.all = eventsRes.value.total
  }
}

const loadTodos = async () => {
  if (activeView.value === 'all') return
  loadingTodos.value = true
  try {
    const apiView = activeView.value === 'todos' ? 'all' : activeView.value
    const res = await apiFetch<TodoListResponse>('/api/v1/todos', {
      query: { view: apiView },
    })
    todos.value = res.items
    viewCounts[activeView.value] = res.items.filter((t) => t.status !== 'done').length
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '加载待办失败')
  } finally {
    loadingTodos.value = false
  }
}

const loadEvents = async (page = 1, append = false) => {
  loadingEvents.value = true
  try {
    const query: Record<string, string | number | undefined> = {
      page,
      page_size: 15,
      archived: eventArchiveFilter.value,
      q: eventSearch.value.trim() || undefined,
    }
    if (eventAiFilter.value !== 'all') {
      query.ai_status = eventAiFilter.value
    }

    const res = await apiFetch<EventListResponse>('/api/v1/events', { query })
    eventsPage.value = res.page
    eventsTotal.value = res.total
    if (eventArchiveFilter.value === 'active' && !query.ai_status && !query.q) {
      viewCounts.all = res.total
    }
    events.value = append ? [...events.value, ...res.items] : res.items
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '加载事件流失败')
  } finally {
    loadingEvents.value = false
  }
}

const refreshActiveView = async () => {
  if (activeView.value === 'all') {
    await loadEvents(1)
  } else {
    await loadTodos()
  }
}

const selectView = (view: ShellViewKey) => {
  activeView.value = view
  router.replace({ query: { ...route.query, view } })
  refreshActiveView()
}

const changeEventFilter = (val: string) => {
  eventAiFilter.value = val
  loadEvents(1)
}

const changeArchiveFilter = (val: 'active' | 'archived') => {
  eventArchiveFilter.value = val
  loadEvents(1)
}

const openDeleteEventModal = (ev: EventItem) => {
  pendingDeleteEvent.value = ev
  deleteEventTodos.value = true
}

const confirmDeleteEvent = async () => {
  const target = pendingDeleteEvent.value
  if (!target || deletingEvent.value) return
  deletingEvent.value = true
  try {
    await apiFetch(`/api/v1/events/${target.id}`, {
      method: 'DELETE',
      query: { delete_todos: deleteEventTodos.value },
    })
    events.value = events.value.filter((item) => item.id !== target.id)
    eventsTotal.value = Math.max(0, eventsTotal.value - 1)
    if (eventArchiveFilter.value === 'active' && typeof viewCounts.all === 'number') {
      viewCounts.all = Math.max(0, viewCounts.all - 1)
    }
    pendingDeleteEvent.value = null
    toast.success('事件已删除')
    await Promise.allSettled([loadCounts(), refreshBooks()])
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '删除事件失败')
  } finally {
    deletingEvent.value = false
  }
}

const convertEventToNote = async (ev: EventItem) => {
  if (convertingIds.value.has(ev.id)) return
  const next = new Set(convertingIds.value)
  next.add(ev.id)
  convertingIds.value = next
  const todoCount = ev.todos.length
  try {
    await apiFetch<EventItem>(`/api/v1/events/${ev.id}/convert-to-note`, {
      method: 'POST',
    })
    events.value = events.value.filter((item) => item.id !== ev.id)
    eventsTotal.value = Math.max(0, eventsTotal.value - 1)
    if (eventArchiveFilter.value === 'active' && typeof viewCounts.all === 'number') {
      viewCounts.all = Math.max(0, viewCounts.all - 1)
    }
    await Promise.allSettled([loadCounts(), refreshBooks()])
    toast.success(
      todoCount > 0
        ? `已转化为笔记，${todoCount} 条待办已转为普通记录`
        : '已转化为笔记',
    )
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '转化为笔记失败')
  } finally {
    const cleaned = new Set(convertingIds.value)
    cleaned.delete(ev.id)
    convertingIds.value = cleaned
  }
}

const toggleEventArchive = async (ev: EventItem) => {
  if (archivingIds.value.has(ev.id)) return
  const next = new Set(archivingIds.value)
  next.add(ev.id)
  archivingIds.value = next
  const targetArchived = !ev.is_archived
  try {
    await apiFetch<EventItem>(`/api/v1/events/${ev.id}`, {
      method: 'PATCH',
      body: {
        is_archived: targetArchived,
        archive_todos: targetArchived,
      },
    })
    events.value = events.value.filter((item) => item.id !== ev.id)
    eventsTotal.value = Math.max(0, eventsTotal.value - 1)
    if (eventArchiveFilter.value === 'active') {
      viewCounts.all = Math.max(0, viewCounts.all - 1)
    }
    void refreshBooks()
    toast.success(targetArchived ? '已标记搞定并放入归档' : '已取消归档，恢复至进行中')
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '操作失败')
  } finally {
    const cleaned = new Set(archivingIds.value)
    cleaned.delete(ev.id)
    archivingIds.value = cleaned
  }
}

let searchDebounce: number | null = null
watch(eventSearch, () => {
  if (activeView.value !== 'all') return
  if (searchDebounce !== null) window.clearTimeout(searchDebounce)
  searchDebounce = window.setTimeout(() => {
    loadEvents(1)
  }, 300)
})

const handleQuickAddTodo = async () => {
  const title = quickTodo.title.trim()
  if (!title || quickSubmitting.value) return

  quickSubmitting.value = true
  try {
    await apiFetch<TodoItem>('/api/v1/todos', {
      method: 'POST',
      body: {
        book_id: quickTodo.bookId || defaultBook.value?.id || null,
        title,
        priority: quickTodo.priority,
        due_at: null,
      },
    })
    quickTodo.title = ''
    toast.success('待办已添加（无截止日期）')
    if (activeView.value === 'today' || activeView.value === 'upcoming') {
      activeView.value = 'todos'
      router.replace({ query: { ...route.query, view: 'todos' } })
    }
    await Promise.allSettled([refreshActiveView(), loadCounts(), refreshBooks()])
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '新增待办失败')
  } finally {
    quickSubmitting.value = false
  }
}

const toggleTodo = async (todo: TodoItem, parentEvent?: EventItem) => {
  const prevStatus = todo.status
  const nextStatus = prevStatus === 'done' ? 'pending' : 'done'
  todo.status = nextStatus

  try {
    const updated = await apiFetch<TodoItem>(`/api/v1/todos/${todo.id}`, {
      method: 'PATCH',
      body: { status: nextStatus },
    })
    Object.assign(todo, updated)
    if (parentEvent) {
      const idx = parentEvent.todos.findIndex((t) => t.id === todo.id)
      if (idx >= 0) parentEvent.todos[idx] = updated
    }
    await Promise.allSettled([loadCounts(), refreshBooks()])
  } catch (err) {
    todo.status = prevStatus
    toast.error(err instanceof Error ? err.message : '更新待办状态失败')
  }
}

const deleteTodo = async (todo: TodoItem) => {
  try {
    await apiFetch(`/api/v1/todos/${todo.id}`, { method: 'DELETE' })
    todos.value = todos.value.filter((t) => t.id !== todo.id)
    toast.success('待办已删除')
    await Promise.allSettled([loadCounts(), refreshBooks()])
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '删除待办失败')
  }
}

const triggerEventAnalyze = async (ev: EventItem) => {
  if (analyzingIds.value.has(ev.id)) return
  const nextSet = new Set(analyzingIds.value)
  nextSet.add(ev.id)
  analyzingIds.value = nextSet

  try {
    const updated = await apiFetch<EventItem>(`/api/v1/events/${ev.id}/analyze`, {
      method: 'POST',
      body: { strategy: 'replace_uncompleted' },
    })
    const idx = events.value.findIndex((item) => item.id === ev.id)
    if (idx >= 0) {
      events.value[idx] = updated
    }
    toast.info('已提交大模型重新分析')
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '触发 AI 分析失败')
  } finally {
    const cleaned = new Set(analyzingIds.value)
    cleaned.delete(ev.id)
    analyzingIds.value = cleaned
  }
}

const openLightbox = (images: EventImageItem[], index = 0) => {
  lightboxImages.value = images
  lightboxIndex.value = index
  lightboxOpen.value = true
}

const openTodoEventLightbox = async (todo: TodoItem) => {
  if (!todo.event_id) return
  try {
    const ev = await apiFetch<EventItem>(`/api/v1/events/${todo.event_id}`)
    if (ev.images.length > 0) {
      openLightbox(ev.images, 0)
    } else {
      router.push(`/events/${todo.event_id}`)
    }
  } catch {
    router.push(`/events/${todo.event_id}`)
  }
}

const handleEventCreated = async (created: EventItem) => {
  if (activeView.value === 'all') {
    events.value = [created, ...events.value.filter((item) => item.id !== created.id)]
    eventsTotal.value += 1
  }
  await Promise.allSettled([loadCounts(), refreshActiveView()])
}

const handleBookSaved = (_book: EventBookItem) => {
  // AppShell 内已调用 refreshBooks
}

const handleStreamMessage = async (msg: EventStreamMessage) => {
  const idx = events.value.findIndex((e) => e.id === msg.event_id)

  if (msg.type === 'event.ai_processing') {
    if (idx >= 0 && events.value[idx]) {
      events.value[idx] = { ...events.value[idx]!, ai_status: 'processing', ai_error: '' }
    }
    return
  }

  if (msg.type === 'event.ai_completed') {
    toast.success(msg.title ? `AI 已完成分析：${msg.title}` : 'AI 已完成事件分析')
    if (idx >= 0) {
      try {
        const fresh = await apiFetch<EventItem>(`/api/v1/events/${msg.event_id}`, {
          skipAuthRedirect: true,
        })
        events.value[idx] = fresh
      } catch {
        await loadEvents(1)
      }
    }
    await Promise.allSettled([loadCounts(), refreshBooks(), activeView.value !== 'all' ? loadTodos() : Promise.resolve()])
    return
  }

  if (msg.type === 'event.ai_failed') {
    const errText = typeof msg.ai_error === 'string' && msg.ai_error ? msg.ai_error : '大模型解析失败'
    toast.error(`事件 AI 分析失败：${errText}`)
    if (idx >= 0 && events.value[idx]) {
      events.value[idx] = { ...events.value[idx]!, ai_status: 'failed', ai_error: errText }
    }
  }
}

onEventStream(handleStreamMessage)

onMounted(async () => {
  await Promise.allSettled([refreshBooks(), loadCounts(), refreshActiveView()])
})

onUnmounted(() => {
  if (searchDebounce !== null) {
    window.clearTimeout(searchDebounce)
  }
})
</script>

<style scoped>
.workspace-wrap {
  max-width: 960px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.paste-tip {
  font-size: 11.5px;
  color: var(--ink-3);
  padding: 4px 8px;
  border-radius: 6px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
}

.quick-todo-bar {
  display: grid;
  grid-template-columns: 152px minmax(0, 1fr) 108px auto;
  gap: 8px;
  padding: 10px;
  border-radius: 12px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
}

.quick-book-select,
.quick-priority-select,
.quick-title-input {
  background: var(--bg-surface);
}

.workspace-section {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.search-wrap {
  width: 240px;
  max-width: 100%;
}

.search-input {
  padding: 6px 10px;
  font-size: 12px;
}

.todo-board-list {
  gap: 4px;
}

.workspace-todo-row {
  padding: 9px 10px;
  margin: 0 -10px;
}

.todo-main-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  flex: 1;
}

.todo-sub-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 11px;
  color: var(--ink-3);
}

.todo-book-link:hover,
.meta-book-link:hover {
  color: var(--ink-1);
  text-decoration: underline;
}

.todo-source-link {
  color: var(--accent-blue);
}

.todo-source-link:hover {
  text-decoration: underline;
}

.todo-right-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.todo-mini-thumb {
  width: 34px;
  height: 24px;
  border-radius: 5px;
  overflow: hidden;
  border: 1px solid var(--line);
  padding: 0;
  background: var(--bg-subtle);
  cursor: pointer;
  flex-shrink: 0;
}

.todo-mini-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.row-delete-btn {
  opacity: 0;
  transition: opacity 0.12s ease;
}

.workspace-todo-row:hover .row-delete-btn,
.row-delete-btn:focus-visible {
  opacity: 1;
}

.event-title-wrap {
  min-width: 0;
}

.event-title-link:hover {
  color: var(--accent-blue);
}

.event-top-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.mini-spinner {
  width: 10px;
  height: 10px;
  border-width: 1.5px;
}

.ai-error-note {
  font-size: 12px;
  color: var(--red);
  padding: 8px 11px;
  border-radius: 8px;
  background: var(--red-soft);
}

.load-more-row {
  display: flex;
  justify-content: center;
  padding-top: 12px;
}

.delete-warn {
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.6;
}

.delete-checkbox-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  color: var(--ink-1);
  cursor: pointer;
}

@media (max-width: 720px) {
  .workspace-wrap {
    gap: 14px;
  }

  .paste-tip {
    display: none;
  }

  .quick-todo-bar {
    grid-template-columns: 1fr 1fr;
    padding: 10px;
  }

  .quick-title-input {
    grid-column: 1 / -1;
    order: -1;
  }

  .quick-todo-bar button[type="submit"] {
    grid-column: 1 / -1;
  }

  .filter-bar {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .filter-bar .tag-list {
    flex-wrap: nowrap;
    overflow-x: auto;
    padding-bottom: 2px;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
  }

  .filter-bar .tag-list::-webkit-scrollbar {
    display: none;
  }

  .search-wrap {
    width: 100%;
  }

  .workspace-todo-row {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    margin: 0;
    padding: 10px 8px;
    border-bottom: 1px solid var(--line);
    border-radius: 0;
  }

  .workspace-todo-row:last-child {
    border-bottom: none;
  }

  .todo-right-actions {
    justify-content: flex-end;
    padding-left: 28px;
  }

  .row-delete-btn {
    opacity: 1;
  }

  .event-top-actions {
    width: 100%;
    justify-content: flex-end;
    padding-top: 6px;
    border-top: 1px dashed var(--line);
    flex-wrap: wrap;
  }
}
</style>
