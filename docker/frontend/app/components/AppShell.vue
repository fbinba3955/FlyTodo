<template>
  <div class="shell-root">
    <!-- 移动端顶栏（简洁顶栏：菜单抽屉 + 品牌 + 主题切换） -->
    <header class="mobile-topbar">
      <button type="button" class="icon-btn" aria-label="打开导航" @click="mobileNavOpen = true">
        <span class="hamburger">☰</span>
      </button>
      <NuxtLink to="/" class="brand-left">
        <BrandLogo :size="25" />
        <span class="brand-name">FlyTodo</span>
      </NuxtLink>
      <div class="mobile-topbar-actions">
        <button
          type="button"
          class="icon-btn"
          :title="resolvedTheme === 'dark' ? '切换浅色模式' : '切换深色模式'"
          @click="toggleTheme"
        >
          {{ resolvedTheme === 'dark' ? '☀' : '☾' }}
        </button>
      </div>
    </header>

    <!-- 移动端遮罩 -->
    <div v-if="mobileNavOpen" class="mobile-backdrop" @click="mobileNavOpen = false" />

    <!-- 左侧导航栏 -->
    <aside class="shell-sidebar" :class="{ open: mobileNavOpen }">
      <div class="brand-row">
        <NuxtLink to="/" class="brand-left" @click="mobileNavOpen = false">
          <BrandLogo :size="26" />
          <span class="brand-name">FlyTodo</span>
        </NuxtLink>
        <div class="brand-actions">
          <button
            type="button"
            class="icon-btn"
            :title="resolvedTheme === 'dark' ? '切换浅色模式' : '切换深色模式'"
            @click="toggleTheme"
          >
            {{ resolvedTheme === 'dark' ? '☀' : '☾' }}
          </button>
          <button
            type="button"
            class="icon-btn mobile-close-btn"
            aria-label="关闭导航"
            @click="mobileNavOpen = false"
          >
            ×
          </button>
        </div>
      </div>

      <div class="side-section">
        <div class="side-label"><span>视图</span></div>
        <nav class="nav-group" aria-label="全局视图">
          <button
            v-for="item in GLOBAL_VIEWS"
            :key="item.key"
            type="button"
            class="nav-item"
            :class="{ active: activeView === item.key }"
            @click="handleSelectView(item.key)"
          >
            <span class="nav-text">{{ item.label }}</span>
            <span v-if="getViewCount(item.key) !== undefined" class="nav-num">
              {{ getViewCount(item.key) }}
            </span>
          </button>
          <NuxtLink
            to="/notes"
            class="nav-item"
            :class="{ active: route.path === '/notes' }"
            @click="mobileNavOpen = false"
          >
            <span class="nav-text">笔记</span>
            <span class="nav-num">{{ totalNoteCount }}</span>
          </NuxtLink>
        </nav>
      </div>

      <div class="side-section side-books">
        <div class="side-label">
          <span>事件簿</span>
          <button type="button" class="side-add-btn" @click="openBookModal()">+ 新建</button>
        </div>

        <nav class="nav-group" aria-label="事件簿列表">
          <NuxtLink
            v-for="book in books"
            :key="book.id"
            :to="`/books/${book.id}`"
            class="nav-item"
            :class="{ active: resolvedActiveBookId === book.id }"
            @click="mobileNavOpen = false"
          >
            <span class="nav-left">
              <img
                v-if="book.cover_thumb_url || book.cover_url"
                :src="resolveAssetUrl(book.cover_thumb_url || book.cover_url)"
                :alt="book.name"
                class="book-mini-cover"
              />
              <span
                v-else
                class="book-dot"
                :style="{ background: book.cover_color || '#64748B' }"
              />
              <span class="nav-text">{{ book.name }}</span>
            </span>
            <span class="nav-num">{{ book.event_count }}</span>
          </NuxtLink>
        </nav>
      </div>

      <div class="side-bottom">
        <NuxtLink to="/settings" class="user-entry" @click="mobileNavOpen = false">
          <span class="avatar">{{ userInitial }}</span>
          <span class="user-name truncate">{{ user?.display_name || user?.username || '用户' }}</span>
        </NuxtLink>
        <div class="bottom-links">
          <NuxtLink
            to="/settings"
            class="btn-text btn-sm"
            :class="{ 'link-active': route.path === '/settings' }"
            @click="mobileNavOpen = false"
          >
            设置
          </NuxtLink>
          <NuxtLink
            v-if="isAdmin"
            to="/admin"
            class="btn-text btn-sm"
            :class="{ 'link-active': route.path.startsWith('/admin') }"
            @click="mobileNavOpen = false"
          >
            后台
          </NuxtLink>
        </div>
      </div>
    </aside>

    <!-- 右侧主内容区 -->
    <main class="shell-main" :class="{ 'full-bleed': fullBleed }">
      <slot :open-composer="openComposer" :open-book-modal="openBookModal" />
    </main>

    <!-- 移动端固定底部导航（对称 4-Tab + 独立悬浮 + 按钮，桌面端隐藏） -->
    <nav class="mobile-bottom-nav" aria-label="移动端主导航">
      <button
        type="button"
        class="mb-item"
        :class="{ active: isMobileBooksTabActive }"
        @click="goMobileBooksTab"
      >
        <svg class="mb-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M4 6.5A2.5 2.5 0 0 1 6.5 4H20v16H6.5A2.5 2.5 0 0 1 4 17.5v-11z" />
          <path d="M8 9h7M8 13h5" />
        </svg>
        <span>事件簿</span>
      </button>

      <button
        type="button"
        class="mb-item"
        :class="{ active: isMobileTodosTabActive }"
        @click="handleSelectView('todos')"
      >
        <span class="mb-icon-wrap">
          <svg class="mb-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <rect x="4" y="4" width="16" height="16" rx="4" />
            <path d="M9 12l2 2 4-4" />
          </svg>
          <span v-if="getViewCount('todos')" class="mb-badge">{{ getViewCount('todos') }}</span>
        </span>
        <span>待办</span>
      </button>

      <NuxtLink
        to="/notes"
        class="mb-item"
        :class="{ active: route.path === '/notes' }"
      >
        <svg class="mb-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M6 4h9l5 5v11a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z" />
          <path d="M14 4v5h5M8 13h8M8 17h5" />
        </svg>
        <span>笔记</span>
      </NuxtLink>

      <NuxtLink
        to="/settings"
        class="mb-item"
        :class="{ active: isMobileMeTabActive }"
      >
        <svg class="mb-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="8.5" r="3.5" />
          <path d="M5 19.5a7 7 0 0 1 14 0" />
        </svg>
        <span>我的</span>
      </NuxtLink>
    </nav>

    <button
      type="button"
      class="mobile-fab"
      aria-label="记录新事件"
      @click="openComposer()"
    >
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round">
        <path d="M12 5v14M5 12h14" />
      </svg>
    </button>

    <!-- 全局复用弹窗 -->
    <BookFormModal
      v-model:open="bookModalOpen"
      :book="editingBook"
      @saved="handleBookSaved"
    />

    <EventComposerModal
      v-model:open="composerOpen"
      :default-book-id="composerTargetBookId"
      :default-entry-type="composerEntryType"
      :initial-files="composerInitialFiles"
      @created="handleEventCreated"
    />
  </div>
</template>

<script setup lang="ts">
import type { EventBookItem, EventEntryType, EventItem } from '~/types/api'

export type ShellViewKey = 'todos' | 'today' | 'upcoming' | 'all'

const GLOBAL_VIEWS: Array<{ key: ShellViewKey; label: string }> = [
  { key: 'todos', label: '全部待办' },
  { key: 'today', label: '今日待办' },
  { key: 'upcoming', label: '即将到期' },
  { key: 'all', label: '全部事件' },
]

const props = withDefaults(
  defineProps<{
    activeView?: ShellViewKey | ''
    activeBookId?: string | null
    viewCounts?: Partial<Record<ShellViewKey, number>>
    composerBookId?: string | null
    enableGlobalPaste?: boolean
    fullBleed?: boolean
  }>(),
  {
    activeView: '',
    activeBookId: null,
    viewCounts: () => ({}),
    composerBookId: null,
    enableGlobalPaste: true,
    fullBleed: false,
  },
)

const emit = defineEmits<{
  'select-view': [view: ShellViewKey]
  'event-created': [event: EventItem]
  'book-saved': [book: EventBookItem]
}>()

const route = useRoute()
const router = useRouter()
const { resolveAssetUrl } = useApi()
const { user, books, isAdmin } = useAuth()
const { resolvedTheme, toggleTheme } = useTheme()

const mobileNavOpen = ref(false)
const bookModalOpen = ref(false)
const editingBook = ref<EventBookItem | null>(null)
const composerOpen = ref(false)
const composerTargetBookId = ref<string | null>(null)
const composerEntryType = ref<EventEntryType>('event')
const composerInitialFiles = ref<File[]>([])

const totalNoteCount = computed(() => {
  return books.value.reduce((sum, b) => sum + (b.note_count || 0), 0)
})

const resolvedActiveBookId = computed(() => {
  if (props.activeBookId) return props.activeBookId
  if (route.path.startsWith('/books/') && typeof route.params.id === 'string') {
    return route.params.id
  }
  return null
})

const isMobileBooksTabActive = computed(() => {
  return route.path.startsWith('/books/') || route.path.startsWith('/events/') || props.activeView === 'all'
})

const isMobileTodosTabActive = computed(() => {
  return route.path === '/' && props.activeView !== 'all'
})

const isMobileMeTabActive = computed(() => {
  return route.path.startsWith('/settings') || route.path.startsWith('/admin')
})

const goMobileBooksTab = () => {
  mobileNavOpen.value = false
  if (route.path.startsWith('/books/')) {
    mobileNavOpen.value = true
    return
  }
  const targetBook = books.value.find((b) => b.is_default) || books.value[0]
  if (targetBook) {
    router.push(`/books/${targetBook.id}`)
  } else {
    handleSelectView('all')
  }
}

const userInitial = computed(() => {
  const name = user.value?.display_name || user.value?.username || 'U'
  return name.slice(0, 1).toUpperCase()
})

const getViewCount = (key: ShellViewKey): number | undefined => {
  return props.viewCounts?.[key]
}

const handleSelectView = (view: ShellViewKey) => {
  mobileNavOpen.value = false
  emit('select-view', view)
  if (route.path !== '/') {
    router.push({ path: '/', query: { view } })
  }
}

const openBookModal = (book: EventBookItem | null = null) => {
  mobileNavOpen.value = false
  editingBook.value = book
  bookModalOpen.value = true
}

const openComposer = (options?: { bookId?: string | null; files?: File[]; entryType?: EventEntryType }) => {
  mobileNavOpen.value = false
  composerTargetBookId.value =
    options?.bookId ?? props.composerBookId ?? resolvedActiveBookId.value ?? null
  composerEntryType.value = options?.entryType || (route.path === '/notes' ? 'note' : 'event')
  composerInitialFiles.value = options?.files ?? []
  composerOpen.value = true
}

const handleBookSaved = (book: EventBookItem) => {
  emit('book-saved', book)
}

const handleEventCreated = (event: EventItem) => {
  composerInitialFiles.value = []
  emit('event-created', event)
}

const handleGlobalPaste = (ev: ClipboardEvent) => {
  if (!props.enableGlobalPaste || composerOpen.value || bookModalOpen.value) return
  if (typeof document !== 'undefined' && document.querySelector('.modal-backdrop, .modal-mask')) return

  const target = ev.target as HTMLElement | null
  const isEditable =
    target &&
    (target.tagName === 'INPUT' ||
      target.tagName === 'TEXTAREA' ||
      target.isContentEditable)

  const items = ev.clipboardData?.items
  if (!items) return

  const mediaFiles: File[] = []
  const audioExtRe = /\.(mp3|wav|m4a|aac|ogg|oga|opus|webm|flac|amr)$/i
  for (const item of Array.from(items)) {
    if (item.kind === 'file') {
      const file = item.getAsFile()
      if (
        file &&
        (file.type.startsWith('image/') ||
          file.type.startsWith('audio/') ||
          audioExtRe.test(file.name))
      ) {
        mediaFiles.push(file)
      }
    }
  }

  if (mediaFiles.length === 0) return
  if (isEditable && mediaFiles.length === 0) return

  ev.preventDefault()
  openComposer({ files: mediaFiles })
}

onMounted(() => {
  window.addEventListener('paste', handleGlobalPaste)
})

onUnmounted(() => {
  window.removeEventListener('paste', handleGlobalPaste)
})

defineExpose({
  openComposer,
  openBookModal,
})
</script>

<style scoped>
.shell-root {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
  background: var(--bg-surface);
}

.mobile-topbar {
  display: none;
}

.mobile-backdrop {
  display: none;
}

.shell-sidebar {
  position: sticky;
  top: 0;
  height: 100vh;
  background: var(--bg-subtle);
  border-right: 1px solid var(--line);
  padding: 18px 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 20px;
  overflow-y: auto;
}

.brand-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 6px;
}

.brand-left {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.brand-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.mobile-close-btn {
  display: none;
  font-size: 18px;
}

.side-section {
  display: flex;
  flex-direction: column;
}

.side-books {
  flex: 1;
  min-height: 0;
}

.side-label {
  font-size: 11px;
  font-weight: 500;
  color: var(--ink-3);
  padding: 0 8px;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.side-add-btn {
  appearance: none;
  border: none;
  background: transparent;
  color: var(--accent-blue);
  font-size: 11px;
  font-weight: 500;
  cursor: pointer;
  padding: 2px 4px;
  border-radius: 4px;
}

.side-add-btn:hover {
  background: var(--accent-blue-soft);
}

.nav-group {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.nav-item {
  width: 100%;
  appearance: none;
  border: none;
  background: transparent;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 8px;
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;
  text-align: left;
  transition: background-color 0.12s ease, color 0.12s ease;
}

.nav-item:hover {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.nav-item.active {
  background: var(--bg-surface);
  color: var(--ink-1);
  font-weight: 600;
  box-shadow: var(--shadow-pill);
}

.nav-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.nav-text {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.nav-num {
  font-size: 11px;
  color: var(--ink-3);
  font-family: var(--mono);
  flex-shrink: 0;
}

.book-dot {
  width: 8px;
  height: 8px;
  border-radius: 3px;
  flex-shrink: 0;
}

.book-mini-cover {
  width: 14px;
  height: 14px;
  border-radius: 4px;
  object-fit: cover;
  flex-shrink: 0;
}

.side-bottom {
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.user-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 2px 4px;
  border-radius: 6px;
}

.user-entry:hover {
  background: var(--bg-hover);
}

.user-name {
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-1);
}

.bottom-links {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.link-active {
  color: var(--accent-blue);
}

.shell-main {
  min-width: 0;
  padding: 26px 34px 36px;
  background: var(--bg-surface);
}

.shell-main.full-bleed {
  padding: 0;
}

.hamburger {
  font-size: 16px;
  line-height: 1;
}

.mobile-bottom-nav,
.mobile-fab {
  display: none;
}

@media (max-width: 768px) {
  .shell-root {
    display: flex;
    flex-direction: column;
  }

  .mobile-topbar {
    position: sticky;
    top: 0;
    z-index: 40;
    min-height: calc(52px + env(safe-area-inset-top, 0px));
    padding: env(safe-area-inset-top, 0px) 14px 0;
    background: color-mix(in srgb, var(--bg-surface) 92%, transparent);
    backdrop-filter: blur(14px);
    -webkit-backdrop-filter: blur(14px);
    border-bottom: 1px solid var(--line);
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
  }

  .mobile-topbar-actions {
    display: flex;
    align-items: center;
    gap: 6px;
  }

  .mobile-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 60;
    background: var(--backdrop);
  }

  .shell-sidebar {
    position: fixed;
    top: 0;
    left: 0;
    bottom: 0;
    z-index: 70;
    width: min(276px, 82vw);
    padding-top: calc(18px + env(safe-area-inset-top, 0px));
    padding-bottom: calc(18px + env(safe-area-inset-bottom, 0px));
    transform: translateX(-100%);
    transition: transform 0.22s ease;
    box-shadow: var(--shadow-modal);
  }

  .shell-sidebar.open {
    transform: translateX(0);
  }

  .mobile-close-btn {
    display: inline-grid;
  }

  .shell-main {
    padding: 14px 14px calc(86px + env(safe-area-inset-bottom, 0px));
  }

  .mobile-bottom-nav {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 45;
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    align-items: center;
    height: calc(58px + env(safe-area-inset-bottom, 0px));
    padding: 4px 8px env(safe-area-inset-bottom, 0px);
    background: color-mix(in srgb, var(--bg-surface) 94%, transparent);
    backdrop-filter: blur(16px);
    -webkit-backdrop-filter: blur(16px);
    border-top: 1px solid var(--line);
  }

  .mb-item {
    appearance: none;
    border: none;
    background: transparent;
    color: var(--ink-3);
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 2px;
    height: 48px;
    border-radius: 10px;
    font-size: 11px;
    font-weight: 500;
    cursor: pointer;
    text-decoration: none;
    transition: color 0.14s ease, background 0.14s ease;
  }

  .mb-item.active {
    color: var(--accent-blue);
    font-weight: 600;
  }

  .mb-icon-wrap {
    position: relative;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }

  .mb-icon {
    width: 21px;
    height: 21px;
  }

  .mb-badge {
    position: absolute;
    top: -5px;
    right: -11px;
    min-width: 16px;
    height: 16px;
    padding: 0 4px;
    border-radius: 999px;
    background: var(--red);
    color: #ffffff;
    font-size: 10px;
    font-weight: 600;
    display: grid;
    place-items: center;
    line-height: 1;
  }

  .mobile-fab {
    position: fixed;
    right: 16px;
    bottom: calc(72px + env(safe-area-inset-bottom, 0px));
    z-index: 46;
    width: 50px;
    height: 50px;
    border-radius: 15px;
    border: none;
    background: var(--btn-bg);
    color: var(--btn-ink);
    display: grid;
    place-items: center;
    cursor: pointer;
    box-shadow: 0 8px 22px rgba(15, 23, 42, 0.24);
    transition: transform 0.14s ease, opacity 0.14s ease;
  }

  .mobile-fab:active {
    transform: scale(0.94);
  }
}
</style>
