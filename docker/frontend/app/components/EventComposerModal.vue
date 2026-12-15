<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      :aria-label="entryType === 'note' ? '新建笔记' : '记录新事件'"
      @click.self="handleClose"
    >
      <form class="modal-card composer-modal" @submit.prevent="handleSubmit">
        <div class="modal-header">
          <div>
            <h2 class="modal-title">{{ entryType === 'note' ? '新建笔记' : '记录新事件' }}</h2>
            <p class="modal-subtitle">
              {{ entryType === 'note' ? '笔记归属对应事件簿，沉淀知识与资料，不会生成活跃待办' : '在下方直接输入内容，或将图片、音频粘贴 / 拖入输入框作为附件' }}
            </p>
          </div>
          <button type="button" class="btn-text" @click="handleClose">关闭</button>
        </div>

        <div class="modal-body">
          <!-- 核心一体化大输入框：顶部大输入区 + 底部附件区 + 附件工具栏 -->
          <div
            class="unified-editor"
            :class="{ dragging: isDragging }"
            @dragover.prevent="isDragging = true"
            @dragleave.prevent="onDragLeave"
            @drop.prevent="onDrop"
            @paste="onPaste"
          >
            <div class="editor-head">
              <span class="editor-md-badge">Markdown</span>
              <div class="seg editor-mode-seg">
                <button
                  type="button"
                  :class="{ active: !previewMode }"
                  @click="previewMode = false"
                >
                  编辑
                </button>
                <button
                  type="button"
                  :class="{ active: previewMode }"
                  @click="previewMode = true"
                >
                  预览
                </button>
              </div>
            </div>

            <textarea
              v-if="!previewMode"
              ref="noteInputRef"
              v-model="note"
              rows="7"
              maxlength="5000"
              class="editor-textarea"
              placeholder="写下事件经过、关键信息、会议记录或补充说明（支持 Markdown：### 标题、**重点**、- 列表、`账号/邮箱`、表格）……&#10;&#10;可直接 Ctrl+V / ⌘V 粘贴截图或音频，也可拖入文件"
              @keydown="onTextareaKeydown"
            />
            <div v-else class="editor-preview">
              <MarkdownView v-if="note.trim()" :content="note" />
              <div v-else class="editor-preview-empty">暂无文字内容，切回「编辑」输入 Markdown 笔记…</div>
            </div>

            <!-- 底部附件托盘（位于大输入框内部最下方） -->
            <div v-if="pendingImages.length > 0 || pendingAudios.length > 0" class="attachment-tray">
              <div class="tray-header">
                <span class="tray-label">附件</span>
                <span class="tray-counts">
                  <template v-if="pendingImages.length > 0">图片 {{ pendingImages.length }}/{{ maxImages }}</template>
                  <template v-if="pendingImages.length > 0 && pendingAudios.length > 0"> · </template>
                  <template v-if="pendingAudios.length > 0">音频 {{ pendingAudios.length }}/{{ MAX_AUDIOS }}</template>
                </span>
              </div>

              <!-- 图片附件横向缩略条 -->
              <div v-if="pendingImages.length > 0" class="att-image-strip">
                <div
                  v-for="(item, idx) in pendingImages"
                  :key="item.uid"
                  class="att-image-chip"
                >
                  <img :src="item.previewUrl" :alt="item.file.name" />
                  <span class="att-idx mono">{{ idx + 1 }}</span>
                  <button
                    type="button"
                    class="att-remove"
                    aria-label="移除图片"
                    @click="removeImage(item.uid)"
                  >
                    ×
                  </button>
                </div>
              </div>

              <!-- 音频附件胶囊列表（支持内联试听） -->
              <div v-if="pendingAudios.length > 0" class="att-audio-list">
                <div
                  v-for="item in pendingAudios"
                  :key="item.uid"
                  class="att-audio-chip"
                >
                  <button
                    type="button"
                    class="audio-play-btn"
                    :aria-label="playingAudioUid === item.uid ? '暂停试听' : '播放试听'"
                    @click="togglePreviewAudio(item)"
                  >
                    {{ playingAudioUid === item.uid ? '❚❚' : '▶' }}
                  </button>
                  <div class="audio-meta">
                    <span class="audio-name" :title="item.file.name">{{ item.file.name }}</span>
                    <span class="audio-size mono">{{ formatBytes(item.file.size) }}</span>
                  </div>
                  <button
                    type="button"
                    class="audio-del-btn"
                    aria-label="移除音频"
                    @click="removeAudio(item.uid)"
                  >
                    ×
                  </button>
                </div>
              </div>
            </div>

            <!-- 输入框最底部的附件操作栏 -->
            <div class="editor-toolbar">
              <div class="toolbar-actions">
                <button
                  type="button"
                  class="attach-btn"
                  :disabled="pendingImages.length >= maxImages"
                  @click="triggerImagePicker"
                >
                  <svg viewBox="0 0 20 20" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.6">
                    <rect x="3" y="4" width="14" height="12" rx="2.5" />
                    <circle cx="7.5" cy="8.5" r="1.2" fill="currentColor" stroke="none" />
                    <path d="M4.5 14l3.5-3.5 2.5 2.5 2-2 3 3" stroke-linecap="round" stroke-linejoin="round" />
                  </svg>
                  <span>图片</span>
                  <span v-if="pendingImages.length > 0" class="attach-badge mono">{{ pendingImages.length }}</span>
                </button>

                <button
                  type="button"
                  class="attach-btn"
                  :disabled="pendingAudios.length >= MAX_AUDIOS"
                  @click="triggerAudioPicker"
                >
                  <svg viewBox="0 0 20 20" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.6">
                    <rect x="7.5" y="3" width="5" height="9" rx="2.5" />
                    <path d="M5 9.5a5 5 0 0 0 10 0M10 14.5V17m-2.5 0h5" stroke-linecap="round" />
                  </svg>
                  <span>音频</span>
                  <span v-if="pendingAudios.length > 0" class="attach-badge mono">{{ pendingAudios.length }}</span>
                </button>
              </div>

              <span class="toolbar-hint">支持粘贴或拖拽图片 / 音频 · ⌘+Enter 提交</span>
            </div>

            <input
              ref="imageInputRef"
              type="file"
              accept="image/*"
              multiple
              class="sr-only"
              @change="onImageChange"
            />
            <input
              ref="audioInputRef"
              type="file"
              accept="audio/*,.mp3,.wav,.m4a,.aac,.ogg,.oga,.opus,.webm,.flac,.amr"
              multiple
              class="sr-only"
              @change="onAudioChange"
            />
          </div>

          <!-- 轻盈属性区：事件簿 + 保存方式 + 标签 -->
          <div class="meta-bar">
            <div class="meta-field">
              <label class="field-label" for="composer-book">归属事件簿</label>
              <select id="composer-book" v-model="selectedBookId" class="select">
                <option v-for="book in books" :key="book.id" :value="book.id">
                  {{ book.name }}{{ book.is_default ? '（默认）' : '' }}
                </option>
              </select>
            </div>

            <div class="meta-field">
              <label class="field-label" for="composer-mode">保存方式</label>
              <div id="composer-mode" class="seg mode-seg">
                <button
                  type="button"
                  :class="{ active: saveMode === 'ai' }"
                  :disabled="!hasAvailableLlm"
                  :title="hasAvailableLlm ? '使用大模型分析总结、提取待办并自动复用标签' : '管理员配置大模型后可用'"
                  @click="saveMode = 'ai'"
                >
                  AI 分析保存
                </button>
                <button
                  type="button"
                  :class="{ active: saveMode === 'raw' }"
                  @click="saveMode = 'raw'"
                >
                  原样保存
                </button>
              </div>
            </div>

            <div v-if="saveMode === 'ai'" class="meta-field">
              <label class="field-label" for="composer-provider">选用模型</label>
              <select
                id="composer-provider"
                v-model="selectedProviderId"
                class="select"
                :disabled="llmOptions.length === 0"
              >
                <option v-if="llmOptions.length === 0" value="">系统默认模型</option>
                <option v-for="opt in llmOptions" :key="opt.id" :value="opt.id">
                  {{ opt.name }}{{ opt.is_default ? '（默认）' : '' }}
                </option>
              </select>
            </div>
          </div>

          <div class="field">
            <div class="field-label">
              <span>标签</span>
              <span class="field-hint">
                {{ saveMode === 'ai' ? '可选，AI 分析时也会优先复用事件簿已有标签' : '可选，按事件簿标签分类筛选' }}
              </span>
            </div>
            <div class="tag-list">
              <button
                v-for="tag in bookTags"
                :key="tag.id"
                type="button"
                class="tag-btn"
                :class="{ active: selectedTagIds.includes(tag.id) }"
                @click="toggleTag(tag.id)"
              >
                <span class="tag-dot" :style="{ background: tag.color }" />
                <span># {{ tag.name }}</span>
              </button>

              <button
                v-for="tagName in newTags"
                :key="`new-${tagName}`"
                type="button"
                class="tag-btn active"
                @click="removeNewTag(tagName)"
              >
                <span># {{ tagName }}</span>
                <span class="tag-x">×</span>
              </button>

              <div v-if="addingTag" class="inline-tag-form">
                <input
                  ref="newTagInputRef"
                  v-model="newTagDraft"
                  type="text"
                  maxlength="32"
                  class="inline-tag-input"
                  placeholder="输入标签回车"
                  @keydown.enter.prevent="confirmNewTag"
                  @keydown.escape.prevent="cancelNewTag"
                  @blur="confirmNewTag"
                />
              </div>
              <button
                v-else
                type="button"
                class="tag-btn add-tag-btn"
                @click="startAddingTag"
              >
                + 新标签
              </button>
            </div>
          </div>
        </div>

        <div class="modal-footer">
          <button type="button" class="btn-secondary" :disabled="submitting" @click="handleClose">
            取消
          </button>
          <button
            type="submit"
            class="btn-primary"
            :disabled="submitting || !hasPayload"
          >
            <span v-if="submitting" class="spinner" />
            <span>{{ saveMode === 'ai' ? '保存并分析' : '原样保存' }}</span>
          </button>
        </div>
      </form>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import type { EventEntryType, EventItem, EventSaveMode, TagItem } from '~/types/api'

interface PendingAttachment {
  uid: string
  file: File
  previewUrl: string
}

const MAX_AUDIOS = 5
const AUDIO_EXT_RE = /\.(mp3|wav|m4a|aac|ogg|oga|opus|webm|flac|amr)$/i

const props = withDefaults(
  defineProps<{
    open: boolean
    defaultBookId?: string | null
    defaultEntryType?: EventEntryType
    initialFiles?: File[]
  }>(),
  {
    defaultBookId: null,
    defaultEntryType: 'event',
    initialFiles: () => [],
  },
)

const emit = defineEmits<{
  close: []
  'update:open': [value: boolean]
  created: [event: EventItem]
}>()

const { apiFetch, apiUpload } = useApi()
const { books, defaultBook, llmOptions, systemInfo, hasAvailableLlm, refreshBooks } = useAuth()
const toast = useToast()

const selectedBookId = ref('')
const selectedProviderId = ref('')
const saveMode = ref<EventSaveMode>('raw')
const entryType = ref<EventEntryType>('event')
const note = ref('')
const previewMode = ref(false)
const pendingImages = ref<PendingAttachment[]>([])
const pendingAudios = ref<PendingAttachment[]>([])
const bookTags = ref<TagItem[]>([])
const selectedTagIds = ref<string[]>([])
const newTags = ref<string[]>([])
const addingTag = ref(false)
const newTagDraft = ref('')
const isDragging = ref(false)
const submitting = ref(false)
const playingAudioUid = ref<string | null>(null)
let previewAudioEl: HTMLAudioElement | null = null

const noteInputRef = ref<HTMLTextAreaElement | null>(null)
const imageInputRef = ref<HTMLInputElement | null>(null)
const audioInputRef = ref<HTMLInputElement | null>(null)
const newTagInputRef = ref<HTMLInputElement | null>(null)

const maxImages = computed(() => systemInfo.value?.max_images_per_event || 9)
const maxImageSizeMb = computed(() => systemInfo.value?.max_image_size_mb || 15)
const maxAudioSizeMb = computed(() => Math.max(30, maxImageSizeMb.value))
const hasPayload = computed(
  () => pendingImages.value.length > 0 || pendingAudios.value.length > 0 || note.value.trim().length > 0,
)

const isAudioFile = (file: File): boolean => {
  return file.type.startsWith('audio/') || AUDIO_EXT_RE.test(file.name)
}

const isImageFile = (file: File): boolean => {
  return file.type.startsWith('image/')
}

const formatBytes = (bytes: number): string => {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

const stopPreviewAudio = () => {
  if (previewAudioEl) {
    previewAudioEl.pause()
    previewAudioEl.src = ''
    previewAudioEl = null
  }
  playingAudioUid.value = null
}

const togglePreviewAudio = (item: PendingAttachment) => {
  if (playingAudioUid.value === item.uid && previewAudioEl) {
    stopPreviewAudio()
    return
  }
  stopPreviewAudio()
  const audio = new Audio(item.previewUrl)
  audio.onended = () => {
    playingAudioUid.value = null
  }
  audio.play().catch(() => {
    toast.error('当前浏览器不支持试听该音频格式')
    playingAudioUid.value = null
  })
  previewAudioEl = audio
  playingAudioUid.value = item.uid
}

const clearAttachments = () => {
  stopPreviewAudio()
  for (const item of pendingImages.value) URL.revokeObjectURL(item.previewUrl)
  for (const item of pendingAudios.value) URL.revokeObjectURL(item.previewUrl)
  pendingImages.value = []
  pendingAudios.value = []
}

const addMediaFiles = (files: File[]) => {
  if (files.length === 0) return

  let addedImages = 0
  let addedAudios = 0

  for (const rawFile of files) {
    if (isImageFile(rawFile)) {
      if (pendingImages.value.length >= maxImages.value) {
        toast.info(`最多上传 ${maxImages.value} 张图片`)
        continue
      }
      if (rawFile.size > maxImageSizeMb.value * 1024 * 1024) {
        toast.error(`图片「${rawFile.name || '粘贴截图'}」超过 ${maxImageSizeMb.value} MB 限制`)
        continue
      }
      const normalized = rawFile.name
        ? rawFile
        : new File([rawFile], `pasted-${Date.now()}.png`, { type: rawFile.type || 'image/png' })
      pendingImages.value.push({
        uid: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
        file: normalized,
        previewUrl: URL.createObjectURL(normalized),
      })
      addedImages++
    } else if (isAudioFile(rawFile)) {
      if (pendingAudios.value.length >= MAX_AUDIOS) {
        toast.info(`单个事件最多上传 ${MAX_AUDIOS} 个音频附件`)
        continue
      }
      if (rawFile.size > maxAudioSizeMb.value * 1024 * 1024) {
        toast.error(`音频「${rawFile.name || '粘贴音频'}」超过 ${maxAudioSizeMb.value} MB 限制`)
        continue
      }
      const ext = rawFile.type.split('/')[1]?.split(';')[0] || 'mp3'
      const normalized = rawFile.name
        ? rawFile
        : new File([rawFile], `audio-${Date.now()}.${ext}`, { type: rawFile.type || 'audio/mpeg' })
      pendingAudios.value.push({
        uid: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
        file: normalized,
        previewUrl: URL.createObjectURL(normalized),
      })
      addedAudios++
    } else {
      toast.info(`已忽略不支持的文件「${rawFile.name || '未命名'}」，仅支持图片与音频`)
    }
  }

  if (addedImages > 0 && addedAudios > 0) {
    toast.info(`已添加 ${addedImages} 张图片与 ${addedAudios} 个音频`)
  }
}

const removeImage = (uid: string) => {
  const idx = pendingImages.value.findIndex((item) => item.uid === uid)
  if (idx === -1) return
  URL.revokeObjectURL(pendingImages.value[idx].previewUrl)
  pendingImages.value.splice(idx, 1)
}

const removeAudio = (uid: string) => {
  if (playingAudioUid.value === uid) stopPreviewAudio()
  const idx = pendingAudios.value.findIndex((item) => item.uid === uid)
  if (idx === -1) return
  URL.revokeObjectURL(pendingAudios.value[idx].previewUrl)
  pendingAudios.value.splice(idx, 1)
}

const triggerImagePicker = () => imageInputRef.value?.click()
const triggerAudioPicker = () => audioInputRef.value?.click()

const onImageChange = (ev: Event) => {
  const input = ev.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  addMediaFiles(files)
}

const onAudioChange = (ev: Event) => {
  const input = ev.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  addMediaFiles(files)
}

const onDragLeave = (ev: DragEvent) => {
  const current = ev.currentTarget as HTMLElement | null
  const related = ev.relatedTarget as Node | null
  if (!current || !related || !current.contains(related)) {
    isDragging.value = false
  }
}

const onDrop = (ev: DragEvent) => {
  isDragging.value = false
  const files = Array.from(ev.dataTransfer?.files || [])
  addMediaFiles(files)
}

const onPaste = (ev: ClipboardEvent) => {
  const items = ev.clipboardData?.items
  if (!items) return

  const mediaFiles: File[] = []
  for (const item of Array.from(items)) {
    if (item.kind === 'file') {
      const file = item.getAsFile()
      if (file && (isImageFile(file) || isAudioFile(file))) {
        mediaFiles.push(file)
      }
    }
  }
  if (mediaFiles.length > 0) {
    ev.preventDefault()
    addMediaFiles(mediaFiles)
    toast.info(`已从剪贴板添加 ${mediaFiles.length} 个附件`)
  }
}

const onTextareaKeydown = (ev: KeyboardEvent) => {
  if ((ev.metaKey || ev.ctrlKey) && ev.key === 'Enter' && hasPayload.value && !submitting.value) {
    ev.preventDefault()
    void handleSubmit()
  }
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

const toggleTag = (tagId: string) => {
  const idx = selectedTagIds.value.indexOf(tagId)
  if (idx >= 0) selectedTagIds.value.splice(idx, 1)
  else selectedTagIds.value.push(tagId)
}

const startAddingTag = async () => {
  addingTag.value = true
  newTagDraft.value = ''
  await nextTick()
  newTagInputRef.value?.focus()
}

const confirmNewTag = () => {
  const cleaned = newTagDraft.value.replace(/^#+/, '').trim()
  addingTag.value = false
  newTagDraft.value = ''
  if (!cleaned) return

  const existing = bookTags.value.find((t) => t.name.toLowerCase() === cleaned.toLowerCase())
  if (existing) {
    if (!selectedTagIds.value.includes(existing.id)) {
      selectedTagIds.value.push(existing.id)
    }
    return
  }
  if (!newTags.value.some((n) => n.toLowerCase() === cleaned.toLowerCase())) {
    newTags.value.push(cleaned)
  }
}

const cancelNewTag = () => {
  addingTag.value = false
  newTagDraft.value = ''
}

const removeNewTag = (name: string) => {
  newTags.value = newTags.value.filter((n) => n !== name)
}

const resetForm = async () => {
  clearAttachments()
  note.value = ''
  previewMode.value = false
  selectedTagIds.value = []
  newTags.value = []
  addingTag.value = false
  newTagDraft.value = ''

  selectedBookId.value = props.defaultBookId || defaultBook.value?.id || books.value[0]?.id || ''
  entryType.value = props.defaultEntryType || 'event'
  saveMode.value = hasAvailableLlm.value ? 'ai' : 'raw'
  const defModel = llmOptions.value.find((m) => m.is_default) || llmOptions.value[0]
  selectedProviderId.value = defModel?.id || ''

  if (props.initialFiles && props.initialFiles.length > 0) {
    addMediaFiles(props.initialFiles)
  }
  if (selectedBookId.value) {
    void loadBookTags(selectedBookId.value)
  }
  await nextTick()
  noteInputRef.value?.focus()
}

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      void resetForm()
    } else {
      clearAttachments()
    }
  },
)

watch(selectedBookId, (nextBookId, prevBookId) => {
  if (props.open && nextBookId && nextBookId !== prevBookId) {
    selectedTagIds.value = []
    void loadBookTags(nextBookId)
  }
})

onUnmounted(() => {
  clearAttachments()
})

const handleClose = () => {
  if (submitting.value) return
  stopPreviewAudio()
  emit('update:open', false)
  emit('close')
}

const handleSubmit = async () => {
  if (!hasPayload.value) {
    toast.error('请至少填写内容，或添加图片 / 音频附件')
    return
  }

  submitting.value = true
  try {
    const fd = new FormData()
    if (selectedBookId.value) fd.append('book_id', selectedBookId.value)
    fd.append('note', note.value.trim())
    fd.append('save_mode', saveMode.value)
    fd.append('entry_type', entryType.value)
    if (saveMode.value === 'ai' && selectedProviderId.value) {
      fd.append('provider_id', selectedProviderId.value)
    }
    if (selectedTagIds.value.length > 0) {
      fd.append('tag_ids', JSON.stringify(selectedTagIds.value))
    }
    if (newTags.value.length > 0) {
      fd.append('new_tags', JSON.stringify(newTags.value))
    }
    fd.append('source', 'web')
    fd.append(
      'client_request_id',
      typeof crypto !== 'undefined' && crypto.randomUUID
        ? crypto.randomUUID()
        : `web-${Date.now()}-${Math.random().toString(36).slice(2)}`,
    )

    for (const item of pendingImages.value) {
      fd.append('images', item.file, item.file.name)
    }
    for (const item of pendingAudios.value) {
      fd.append('audios', item.file, item.file.name)
    }

    const created = await apiUpload<EventItem>('/api/v1/events', fd)
    void refreshBooks()
    toast.success(
      entryType.value === 'note'
        ? (saveMode.value === 'ai' ? '笔记已提交，大模型正在后台整理总结' : '笔记已保存')
        : (saveMode.value === 'ai' ? '事件已提交，大模型正在后台解析' : '事件已原样保存'),
    )
    emit('created', created)
    emit('update:open', false)
    emit('close')
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '提交事件失败'
    toast.error(msg)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.composer-modal {
  max-width: 680px;
}

.unified-editor {
  border: 1.5px solid var(--line-strong);
  border-radius: 12px;
  background: var(--bg-surface);
  overflow: hidden;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, background 0.15s ease;
}

.unified-editor:focus-within {
  border-color: var(--accent-blue);
  box-shadow: 0 0 0 3px var(--accent-blue-soft);
}

.unified-editor.dragging {
  border-color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.editor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 12px;
  border-bottom: 1px solid var(--line);
  background: var(--bg-subtle);
}

.editor-md-badge {
  font-size: 11px;
  font-weight: 500;
  color: var(--ink-3);
  letter-spacing: 0.02em;
}

.editor-mode-seg button {
  padding: 2px 9px;
  font-size: 11px;
}

.editor-textarea {
  width: 100%;
  min-height: 158px;
  border: none;
  background: transparent;
  color: var(--ink-1);
  padding: 14px 16px 12px;
  font-size: 14px;
  line-height: 1.65;
  font-family: var(--sans);
  resize: vertical;
  outline: none;
  display: block;
}

.editor-preview {
  min-height: 158px;
  max-height: 300px;
  overflow-y: auto;
  padding: 14px 16px 12px;
}

.editor-preview-empty {
  color: var(--ink-3);
  font-size: 13px;
}

.editor-textarea::placeholder {
  color: var(--ink-3);
}

/* 输入框底部的附件托盘 */
.attachment-tray {
  padding: 10px 14px 12px;
  border-top: 1px solid var(--line);
  background: var(--bg-subtle);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.tray-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11.5px;
  color: var(--ink-3);
}

.tray-label {
  font-weight: 500;
  color: var(--ink-2);
}

.att-image-strip {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.att-image-chip {
  position: relative;
  width: 72px;
  height: 54px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--line-strong);
  background: var(--bg-surface);
}

.att-image-chip img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.att-idx {
  position: absolute;
  left: 4px;
  bottom: 4px;
  font-size: 9.5px;
  padding: 0 4px;
  border-radius: 4px;
  background: rgba(15, 23, 42, 0.72);
  color: #ffffff;
}

.att-remove {
  position: absolute;
  top: 3px;
  right: 3px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  border: none;
  background: rgba(15, 23, 42, 0.76);
  color: #ffffff;
  font-size: 12px;
  line-height: 1;
  cursor: pointer;
  display: grid;
  place-items: center;
}

.att-audio-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.att-audio-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  max-width: 280px;
  padding: 6px 10px 6px 7px;
  border-radius: 9px;
  border: 1px solid var(--line-strong);
  background: var(--bg-surface);
}

.audio-play-btn {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: none;
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
  font-size: 10px;
  cursor: pointer;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.audio-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.audio-name {
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-1);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.audio-size {
  font-size: 10.5px;
  color: var(--ink-3);
}

.audio-del-btn {
  border: none;
  background: transparent;
  color: var(--ink-3);
  font-size: 14px;
  line-height: 1;
  cursor: pointer;
  padding: 2px 4px;
  border-radius: 4px;
}

.audio-del-btn:hover {
  color: var(--red);
  background: var(--bg-hover);
}

/* 输入框最底边操作栏 */
.editor-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  padding: 8px 12px;
  border-top: 1px solid var(--line);
  background: var(--bg-subtle);
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.attach-btn {
  appearance: none;
  border: 1px solid var(--line-strong);
  background: var(--bg-surface);
  color: var(--ink-2);
  padding: 5px 10px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-family: var(--sans);
  transition: all 0.14s ease;
}

.attach-btn:hover:not(:disabled) {
  color: var(--ink-1);
  border-color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.attach-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.attach-badge {
  font-size: 10.5px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.toolbar-hint {
  font-size: 11px;
  color: var(--ink-3);
}

/* 下方轻盈属性栏 */
.meta-bar {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
  gap: 10px;
  align-items: end;
}

.meta-field {
  display: flex;
  flex-direction: column;
}

.mode-seg {
  width: 100%;
  display: grid;
  grid-template-columns: 1fr 1fr;
}

.mode-seg button {
  padding: 6px 8px;
}

.mode-seg button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.tag-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}

.tag-x {
  margin-left: 2px;
  opacity: 0.7;
}

.add-tag-btn {
  border: 1px dashed var(--line-strong);
  background: transparent;
}

.inline-tag-form {
  display: inline-flex;
}

.inline-tag-input {
  width: 128px;
  border: 1px solid var(--accent-blue);
  border-radius: 999px;
  padding: 3px 10px;
  font-size: 12px;
  color: var(--ink-1);
  background: var(--bg-surface);
  font-family: var(--sans);
  outline: none;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
}

@media (max-width: 640px) {
  .editor-textarea,
  .editor-preview {
    min-height: 126px;
    padding: 12px 13px 10px;
  }

  .toolbar-hint {
    display: none;
  }

  .attach-btn {
    padding: 7px 12px;
    min-height: 36px;
  }

  .meta-bar {
    grid-template-columns: 1fr;
  }

  .att-audio-chip {
    max-width: 100%;
    width: 100%;
  }

  .modal-footer {
    display: grid;
    grid-template-columns: 1fr 2fr;
  }
}
</style>
