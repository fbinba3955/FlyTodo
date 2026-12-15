<template>
  <div class="shell-root">
    <!-- 移动端顶栏 -->
    <header class="mobile-topbar">
      <button type="button" class="icon-btn" aria-label="打开导航" @click="mobileNavOpen = true">
        <span class="hamburger">☰</span>
      </button>
      <NuxtLink to="/" class="brand-left">
        <BrandLogo :size="26" />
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
        <button type="button" class="btn-primary btn-sm" @click="openComposer()">
          + 记录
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

    <!-- 全局复用弹窗 -->
    <BookFormModal
      v-model:open="bookModalOpen"
      :book="editingBook"
      @saved="handleBookSaved"
    />

    <EventComposerModal
      v-model:open="composerOpen"
      :default-book-id="composerTargetBookId"
      :initial-files="composerInitialFiles"
      @created="handleEventCreated"
    />
  </div>
</template>

<script setup lang="ts">
import type { EventBookItem, EventItem } from '~/types/api'

export type ShellViewKey = 'today' | 'upcoming' | 'all'

const GLOBAL_VIEWS: Array<{ key: ShellViewKey; label: string }> = [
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
const composerInitialFiles = ref<File[]>([])

const resolvedActiveBookId = computed(() => {
  if (props.activeBookId) return props.activeBookId
  if (route.path.startsWith('/books/') && typeof route.params.id === 'string') {
    return route.params.id
  }
  return null
})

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

const openComposer = (options?: { bookId?: string | null; files?: File[] }) => {
  mobileNavOpen.value = false
  composerTargetBookId.value =
    options?.bookId ?? props.composerBookId ?? resolvedActiveBookId.value ?? null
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

@media (max-width: 768px) {
  .shell-root {
    display: flex;
    flex-direction: column;
  }

  .mobile-topbar {
    position: sticky;
    top: 0;
    z-index: 40;
    height: 52px;
    padding: 0 14px;
    background: var(--bg-surface);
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
    width: 256px;
    transform: translateX(-100%);
    transition: transform 0.2s ease;
    box-shadow: var(--shadow-modal);
  }

  .shell-sidebar.open {
    transform: translateX(0);
  }

  .mobile-close-btn {
    display: inline-grid;
  }

  .shell-main {
    padding: 18px 16px 28px;
  }
}
</style>
