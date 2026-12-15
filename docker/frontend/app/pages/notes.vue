<template>
  <AppShell
    @event-created="handleNoteCreated"
    @book-saved="handleBookSaved"
  >
    <template #default="{ openComposer }">
      <div class="notes-wrap">
        <!-- 顶部标题栏 -->
        <header class="book-header">
          <div class="book-head-left">
            <div>
              <h1 class="book-title">笔记</h1>
              <p class="book-desc">
                汇总所有事件簿中沉淀的知识笔记与已转化记录（不出现在事件流中，不含活跃待办）
              </p>
            </div>
          </div>

          <div class="header-actions">
            <button
              type="button"
              class="btn-primary"
              @click="openComposer({ bookId: selectedBookId || undefined, entryType: 'note' })"
            >
              + 新建笔记
            </button>
          </div>
        </header>

        <!-- 筛选条：按事件簿 + 标签 + 搜索 -->
        <section class="notes-toolbar">
          <div class="chip-scroll">
            <button
              type="button"
              class="tag-btn"
              :class="{ active: !selectedBookId }"
              @click="selectBookFilter('')"
            >
              全部事件簿 ({{ totalAllNotes }})
            </button>
            <button
              v-for="b in books"
              :key="b.id"
              type="button"
              class="tag-btn"
              :class="{ active: selectedBookId === b.id }"
              @click="selectBookFilter(b.id)"
            >
              <span class="book-dot-sm" :style="{ background: b.cover_color || '#64748B' }" />
              <span>{{ b.name }}</span>
              <span class="chip-num">{{ b.note_count || 0 }}</span>
            </button>
          </div>

          <div v-if="selectedBookId && bookTags.length > 0" class="chip-scroll">
            <button
              type="button"
              class="tag-btn"
              :class="{ active: selectedTagIds.length === 0 }"
              @click="selectedTagIds = []"
            >
              全部标签
            </button>
            <button
              v-for="tag in bookTags"
              :key="tag.id"
              type="button"
              class="tag-btn"
              :class="{ active: selectedTagIds.includes(tag.id) }"
              @click="toggleTagFilter(tag.id)"
            >
              <span class="book-dot-sm" :style="{ background: tag.color || '#2563EB' }" />
              <span># {{ tag.name }}</span>
            </button>
          </div>

          <div class="search-row">
            <input
              v-model="searchQuery"
              type="search"
              class="input notes-search"
              placeholder="搜索笔记标题、正文、AI 摘要或关键信息..."
              @keydown.enter.prevent="loadNotes(1)"
            />
          </div>
        </section>

        <!-- 笔记列表 -->
        <div v-if="loading && notes.length === 0" class="empty-state">
          <span class="spinner" />
          <span class="empty-state-desc">正在加载笔记汇总...</span>
        </div>

        <div v-else-if="notes.length === 0" class="empty-state">
          <div class="empty-state-title">
            {{ selectedBookId || selectedTagIds.length || searchQuery ? '没有符合筛选条件的笔记' : '还没有沉淀任何笔记' }}
          </div>
          <div class="empty-state-desc">
            可在事件卡片或事件详情中点击「转化为笔记」将事件与待办一键沉淀为长期记录，也可以直接新建笔记
          </div>
          <button
            type="button"
            class="btn-primary btn-sm"
            @click="openComposer({ bookId: selectedBookId || undefined, entryType: 'note' })"
          >
            + 新建第一篇笔记
          </button>
        </div>

        <div v-else class="event-feed">
          <article v-for="item in notes" :key="item.id" class="event-block note-card">
            <div class="event-top">
              <div class="note-head-main">
                <NuxtLink :to="`/events/${item.id}`" class="event-title note-title-link">
                  {{ getDisplayTitle(item) }}
                </NuxtLink>
                <div class="event-meta">
                  <span>{{ formatRelativeTime(item.converted_to_note_at || item.created_at) }}</span>
                  <span>·</span>
                  <NuxtLink :to="`/books/${item.book_id}`" class="meta-book-link">
                    {{ item.book_name || getBookName(item.book_id) }}
                  </NuxtLink>
                  <span class="mode-pill note-pill">笔记</span>
                  <span v-if="item.ai_status === 'processing' || item.ai_status === 'pending'" class="mode-pill warn">
                    AI 整理中…
                  </span>
                  <span v-else-if="item.ai_status === 'completed'" class="mode-pill ai">
                    AI 已总结
                  </span>
                  <span
                    v-for="tag in item.tags"
                    :key="tag.id"
                    class="meta-tag"
                    :style="{ color: tag.color || 'var(--accent-blue)' }"
                  >
                    #{{ tag.name }}
                  </span>
                </div>
              </div>

              <div class="note-actions">
                <NuxtLink :to="`/events/${item.id}`" class="btn-secondary btn-sm">
                  阅读 / 编辑
                </NuxtLink>
                <button
                  type="button"
                  class="btn-text danger"
                  @click="pendingDelete = item"
                >
                  删除
                </button>
              </div>
            </div>

            <!-- 缩略图 -->
            <div v-if="item.images.length > 0" class="photo-row">
              <button
                v-for="(img, idx) in item.images"
                :key="img.id"
                type="button"
                class="photo-thumb"
                @click="openLightbox(item.images, idx)"
              >
                <img :src="resolveAssetUrl(img.thumb_url || img.original_url)" :alt="img.original_filename || '笔记图片'" loading="lazy" />
              </button>
            </div>

            <!-- 音频 -->
            <EventAudioList v-if="item.audios && item.audios.length > 0" :audios="item.audios" :compact="true" />

            <!-- 摘要 / Markdown 正文 -->
            <div v-if="getNoteBrief(item)" class="brief-text">
              {{ getNoteBrief(item) }}
            </div>
            <div v-else-if="item.note" class="summary-card muted">
              <MarkdownView :content="item.note" :compact="true" />
            </div>
          </article>

          <div v-if="notes.length < total" class="load-more-row">
            <button
              type="button"
              class="btn-secondary"
              :disabled="loading"
              @click="loadNotes(page + 1, true)"
            >
              {{ loading ? '加载中...' : `加载更多笔记（已显示 ${notes.length} / ${total}）` }}
            </button>
          </div>
        </div>
      </div>

      <!-- 灯箱 -->
      <ImageLightbox
        v-model:open="lightboxOpen"
        :images="lightboxImages"
        :initial-index="lightboxIndex"
      />

      <!-- 删除确认弹窗 -->
      <Teleport to="body">
        <div v-if="pendingDelete" class="modal-backdrop" @click.self="pendingDelete = null">
          <div class="modal-card modal-sm">
            <div class="modal-header">
              <h3 class="modal-title">删除笔记「{{ getDisplayTitle(pendingDelete) }}」</h3>
              <button type="button" class="btn-text" @click="pendingDelete = null">关闭</button>
            </div>
            <div class="modal-body">
              <p class="delete-warn">删除后，该笔记关联的原始图片与音频将一并清理且不可恢复。</p>
            </div>
            <div class="modal-footer">
              <button type="button" class="btn-secondary" @click="pendingDelete = null">取消</button>
              <button
                type="button"
                class="btn-danger"
                :disabled="deleting"
                @click="confirmDeleteNote"
              >
                {{ deleting ? '删除中...' : '确认删除' }}
              </button>
            </div>
          </div>
        </div>
      </Teleport>
    </template>
  </AppShell>
</template>

<script setup lang="ts">
import type { EventImageItem, EventItem, EventListResponse, TagItem } from '~/types/api'

const { apiFetch, resolveAssetUrl } = useApi()
const { books, refreshBooks } = useAuth()
const { onEventStream } = useEventsStream()
const toast = useToast()

const notes = ref<EventItem[]>([])
const total = ref(0)
const page = ref(1)
const loading = ref(false)

const selectedBookId = ref('')
const bookTags = ref<TagItem[]>([])
const selectedTagIds = ref<string[]>([])
const searchQuery = ref('')

const pendingDelete = ref<EventItem | null>(null)
const deleting = ref(false)

const lightboxOpen = ref(false)
const lightboxImages = ref<EventImageItem[]>([])
const lightboxIndex = ref(0)

const totalAllNotes = computed(() => {
  return books.value.reduce((sum, b) => sum + (b.note_count || 0), 0)
})

const getBookName = (bookId: string) => {
  return books.value.find((b) => b.id === bookId)?.name || '默认事件簿'
}

const getDisplayTitle = (ev: EventItem): string => {
  if (ev.title?.trim()) return ev.title.trim()
  if (ev.note?.trim()) {
    const first = ev.note.trim().split('\n')[0]?.replace(/^#+\s*/, '') || ''
    return first.length > 36 ? `${first.slice(0, 36)}…` : first
  }
  return `笔记 · ${formatRelativeTime(ev.created_at)}`
}

const getNoteBrief = (ev: EventItem): string => {
  if (ev.ai_brief?.trim()) return ev.ai_brief.trim()
  if (!ev.ai_summary?.trim()) return ''
  const lines = ev.ai_summary.replace(/\r\n?/g, '\n').split('\n').map((l) => l.trim())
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

const formatRelativeTime = (iso: string): string => {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  const now = new Date()
  const sameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  if (sameDay) return `今天 ${hh}:${mm}`
  return `${date.getMonth() + 1}月${date.getDate()}日 ${hh}:${mm}`
}

const loadBookTags = async (bookId: string) => {
  if (!bookId) {
    bookTags.value = []
    return
  }
  try {
    bookTags.value = await apiFetch<TagItem[]>(`/api/v1/books/${bookId}/tags`)
  } catch {
    bookTags.value = []
  }
}

const loadNotes = async (targetPage = 1, append = false) => {
  loading.value = true
  try {
    const query: Record<string, string | number | undefined> = {
      entry_type: 'note',
      archived: 'all',
      page: targetPage,
      page_size: 20,
      book_id: selectedBookId.value || undefined,
      tag_ids: selectedTagIds.value.length > 0 ? selectedTagIds.value.join(',') : undefined,
      q: searchQuery.value.trim() || undefined,
    }
    const res = await apiFetch<EventListResponse>('/api/v1/events', { query })
    page.value = res.page
    total.value = res.total
    notes.value = append ? [...notes.value, ...res.items] : res.items
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '加载笔记列表失败')
  } finally {
    loading.value = false
  }
}

const selectBookFilter = (bookId: string) => {
  if (selectedBookId.value === bookId) return
  selectedBookId.value = bookId
  selectedTagIds.value = []
  void loadBookTags(bookId)
  void loadNotes(1)
}

const toggleTagFilter = (tagId: string) => {
  if (selectedTagIds.value.includes(tagId)) {
    selectedTagIds.value = selectedTagIds.value.filter((id) => id !== tagId)
  } else {
    selectedTagIds.value = [...selectedTagIds.value, tagId]
  }
  void loadNotes(1)
}

let debounceTimer: number | null = null
watch(searchQuery, () => {
  if (!import.meta.client) return
  if (debounceTimer !== null) window.clearTimeout(debounceTimer)
  debounceTimer = window.setTimeout(() => {
    void loadNotes(1)
  }, 260)
})

const openLightbox = (images: EventImageItem[], index: number) => {
  lightboxImages.value = images
  lightboxIndex.value = index
  lightboxOpen.value = true
}

const confirmDeleteNote = async () => {
  const target = pendingDelete.value
  if (!target || deleting.value) return
  deleting.value = true
  try {
    await apiFetch(`/api/v1/events/${target.id}`, {
      method: 'DELETE',
      query: { delete_todos: true },
    })
    notes.value = notes.value.filter((item) => item.id !== target.id)
    total.value = Math.max(0, total.value - 1)
    pendingDelete.value = null
    toast.success('笔记已删除')
    void refreshBooks()
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '删除笔记失败')
  } finally {
    deleting.value = false
  }
}

const handleNoteCreated = async () => {
  await Promise.allSettled([refreshBooks(), loadNotes(1)])
}

const handleBookSaved = () => {
  void refreshBooks()
}

onEventStream(async (msg) => {
  if (msg.type === 'event.ai_completed' || msg.type === 'event.ai_failed') {
    if (notes.value.some((n) => n.id === msg.event_id)) {
      await loadNotes(1)
    }
  }
})

onMounted(async () => {
  await Promise.allSettled([refreshBooks(), loadNotes(1)])
})

onUnmounted(() => {
  if (debounceTimer !== null) window.clearTimeout(debounceTimer)
})
</script>

<style scoped>
.notes-wrap {
  max-width: 960px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.notes-toolbar {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chip-scroll {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.book-dot-sm {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}

.chip-num {
  font-family: var(--mono);
  font-size: 11px;
  opacity: 0.72;
}

.search-row {
  display: flex;
  align-items: center;
}

.notes-search {
  max-width: 340px;
  padding: 7px 11px;
}

.note-head-main {
  min-width: 0;
  flex: 1;
}

.note-title-link:hover {
  color: var(--accent-blue);
}

.meta-book-link:hover {
  color: var(--ink-1);
  text-decoration: underline;
}

.note-pill {
  background: var(--green-soft);
  color: var(--green);
}

.note-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.load-more-row {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}

.delete-warn {
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.6;
}

@media (max-width: 720px) {
  .notes-wrap {
    gap: 14px;
  }

  .chip-scroll {
    flex-wrap: nowrap;
    overflow-x: auto;
    padding-bottom: 2px;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
  }

  .chip-scroll::-webkit-scrollbar {
    display: none;
  }

  .notes-search {
    max-width: 100%;
    width: 100%;
  }

  .note-actions {
    width: 100%;
    justify-content: flex-end;
    padding-top: 6px;
    border-top: 1px dashed var(--line);
  }
}
</style>
