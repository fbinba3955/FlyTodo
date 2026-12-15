<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      :aria-label="isEdit ? '编辑事件簿' : '新建事件簿'"
      @click.self="handleClose"
    >
      <form class="modal-card book-modal" @submit.prevent="handleSubmit">
        <div class="modal-header">
          <div>
            <h2 class="modal-title">{{ isEdit ? '编辑事件簿' : '新建事件簿' }}</h2>
            <p class="modal-subtitle">
              {{ isEdit ? '修改事件簿名称、简介、主题色或封面' : '按项目或主题归类事件、标签与待办' }}
            </p>
          </div>
          <button type="button" class="btn-text" @click="handleClose">关闭</button>
        </div>

        <div class="modal-body">
          <div class="book-preview-row">
            <div
              class="book-cover preview-cover"
              :style="!previewUrl ? { background: coverColor } : undefined"
            >
              <img v-if="previewUrl" :src="previewUrl" alt="封面预览" />
              <span v-else>{{ previewInitial }}</span>
            </div>
            <div class="preview-info">
              <div class="preview-name truncate">{{ name.trim() || '未命名事件簿' }}</div>
              <div class="preview-actions">
                <button type="button" class="btn-secondary btn-sm" @click="triggerFilePicker">
                  {{ previewUrl ? '更换封面' : '上传封面' }}
                </button>
                <button
                  v-if="previewUrl"
                  type="button"
                  class="btn-text btn-sm danger"
                  @click="clearCover"
                >
                  移除封面
                </button>
                <input
                  ref="fileInputRef"
                  type="file"
                  accept="image/*"
                  class="sr-only"
                  @change="onCoverFileChange"
                />
              </div>
            </div>
          </div>

          <div class="field">
            <label class="field-label" for="book-name-input">
              <span>名称</span>
              <span class="field-hint">{{ name.length }} / 64</span>
            </label>
            <input
              id="book-name-input"
              v-model="name"
              type="text"
              maxlength="64"
              class="input"
              placeholder="例如：Q4 版本发版、行政与采购"
              required
            />
          </div>

          <div class="field">
            <label class="field-label" for="book-desc-input">
              <span>简介</span>
              <span class="field-hint">可选</span>
            </label>
            <textarea
              id="book-desc-input"
              v-model="description"
              rows="2"
              maxlength="500"
              class="textarea"
              placeholder="简要描述该事件簿用于沉淀哪些事件与待办"
            />
          </div>

          <div class="field">
            <span class="field-label">主题色</span>
            <div class="color-swatches">
              <button
                v-for="color in PRESET_COLORS"
                :key="color"
                type="button"
                class="color-swatch"
                :class="{ active: coverColor === color }"
                :style="{ background: color }"
                :aria-label="`选择颜色 ${color}`"
                @click="coverColor = color"
              >
                <span v-if="coverColor === color" class="swatch-check">✓</span>
              </button>
            </div>
          </div>

          <!-- 事件簿标签管理（新建可预置，编辑可实时增删改） -->
          <div class="field">
            <div class="field-label">
              <span>标签管理</span>
              <span class="field-hint">
                {{ isEdit ? 'AI 分析会优先复用以下已有标签' : '可选，创建后自动预置供 AI 优先复用' }}
              </span>
            </div>

            <div class="tag-add-row">
              <input
                v-model="newTagName"
                type="text"
                maxlength="32"
                class="input tag-name-input"
                placeholder="输入标签名回车添加（如：会议纪要、账号）"
                @keydown.enter.prevent="handleAddTag"
              />
              <div class="tag-color-mini">
                <button
                  v-for="color in PRESET_COLORS"
                  :key="`new-${color}`"
                  type="button"
                  class="mini-dot"
                  :class="{ active: newTagColor === color }"
                  :style="{ background: color }"
                  @click="newTagColor = color"
                />
              </div>
              <button
                type="button"
                class="btn-secondary btn-sm"
                :disabled="creatingTag || !newTagName.trim()"
                @click="handleAddTag"
              >
                {{ creatingTag ? '添加中' : '+ 添加' }}
              </button>
            </div>

            <!-- 编辑模式：实时管理已有标签 -->
            <template v-if="isEdit">
              <div v-if="loadingTags" class="tag-empty-hint">正在加载标签…</div>
              <div v-else-if="existingTags.length === 0" class="tag-empty-hint">
                暂无标签，可在上方新建或等待 AI 分析自动沉淀
              </div>
              <div v-else class="book-tag-list">
                <div v-for="tag in existingTags" :key="tag.id" class="book-tag-row">
                  <template v-if="editingTagId === tag.id">
                    <div class="book-tag-edit">
                      <input
                        v-model="editTagName"
                        type="text"
                        maxlength="32"
                        class="input tag-edit-input"
                        @keydown.enter.prevent="saveEditTag(tag)"
                        @keydown.escape.prevent="editingTagId = null"
                      />
                      <div class="tag-color-mini">
                        <button
                          v-for="color in PRESET_COLORS"
                          :key="`edit-${color}`"
                          type="button"
                          class="mini-dot"
                          :class="{ active: editTagColor === color }"
                          :style="{ background: color }"
                          @click="editTagColor = color"
                        />
                      </div>
                    </div>
                    <div class="book-tag-ops">
                      <button
                        type="button"
                        class="btn-primary btn-sm"
                        :disabled="savingTagId === tag.id || !editTagName.trim()"
                        @click="saveEditTag(tag)"
                      >
                        保存
                      </button>
                      <button type="button" class="btn-text btn-sm" @click="editingTagId = null">
                        取消
                      </button>
                    </div>
                  </template>
                  <template v-else>
                    <div class="book-tag-info">
                      <span class="mini-dot static" :style="{ background: tag.color || '#2563EB' }" />
                      <span class="book-tag-name"># {{ tag.name }}</span>
                      <span v-if="tag.is_ai_created" class="tag-ai-pill">AI</span>
                      <span class="book-tag-cnt">{{ tag.event_count }} 条</span>
                    </div>
                    <div class="book-tag-ops">
                      <button type="button" class="btn-text btn-sm" @click="startEditTag(tag)">
                        编辑
                      </button>
                      <button type="button" class="btn-text btn-sm danger" @click="removeExistingTag(tag)">
                        删除
                      </button>
                    </div>
                  </template>
                </div>
              </div>
            </template>

            <!-- 新建模式：待创建标签胶囊 -->
            <template v-else>
              <div v-if="draftTags.length > 0" class="draft-tag-wrap">
                <span
                  v-for="item in draftTags"
                  :key="item.name"
                  class="draft-tag-chip"
                >
                  <span class="mini-dot static" :style="{ background: item.color }" />
                  <span># {{ item.name }}</span>
                  <button
                    type="button"
                    class="draft-tag-x"
                    aria-label="移除标签"
                    @click="removeDraftTag(item.name)"
                  >
                    ×
                  </button>
                </span>
              </div>
            </template>
          </div>
        </div>

        <div class="modal-footer">
          <button type="button" class="btn-secondary" :disabled="submitting" @click="handleClose">
            取消
          </button>
          <button type="submit" class="btn-primary" :disabled="submitting || !name.trim()">
            <span v-if="submitting" class="spinner" />
            <span>{{ isEdit ? '保存修改' : '创建事件簿' }}</span>
          </button>
        </div>
      </form>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import type { EventBookItem, TagItem } from '~/types/api'

const PRESET_COLORS = [
  '#2563EB',
  '#475569',
  '#10B981',
  '#7C3AED',
  '#D97706',
  '#DC2626',
  '#DB2777',
  '#0891B2',
]

const props = withDefaults(
  defineProps<{
    open: boolean
    book?: EventBookItem | null
  }>(),
  {
    book: null,
  },
)

const emit = defineEmits<{
  close: []
  'update:open': [value: boolean]
  saved: [book: EventBookItem]
}>()

const { apiFetch, apiUpload, resolveAssetUrl } = useApi()
const { refreshBooks } = useAuth()
const toast = useToast()

const name = ref('')
const description = ref('')
const coverColor = ref(PRESET_COLORS[0]!)
const coverFile = ref<File | null>(null)
const coverObjectUrl = ref<string | null>(null)
const removeExistingCover = ref(false)
const submitting = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)

// 标签管理状态
const existingTags = ref<TagItem[]>([])
const loadingTags = ref(false)
const draftTags = ref<Array<{ name: string; color: string }>>([])
const newTagName = ref('')
const newTagColor = ref(PRESET_COLORS[0]!)
const creatingTag = ref(false)
const editingTagId = ref<string | null>(null)
const editTagName = ref('')
const editTagColor = ref(PRESET_COLORS[0]!)
const savingTagId = ref<string | null>(null)
const tagsChanged = ref(false)

const isEdit = computed(() => Boolean(props.book))

const previewUrl = computed(() => {
  if (coverObjectUrl.value) return coverObjectUrl.value
  if (removeExistingCover.value) return ''
  const existing = props.book?.cover_thumb_url || props.book?.cover_url
  return existing ? resolveAssetUrl(existing) : ''
})

const previewInitial = computed(() => {
  const trimmed = name.value.trim()
  return trimmed ? trimmed.slice(0, 1).toUpperCase() : '簿'
})

const revokeObjectUrl = () => {
  if (coverObjectUrl.value) {
    URL.revokeObjectURL(coverObjectUrl.value)
    coverObjectUrl.value = null
  }
}

const loadBookTags = async (bookId: string) => {
  loadingTags.value = true
  try {
    existingTags.value = await apiFetch<TagItem[]>(`/api/v1/books/${bookId}/tags`)
  } catch {
    existingTags.value = []
  } finally {
    loadingTags.value = false
  }
}

const handleAddTag = async () => {
  const cleaned = newTagName.value.trim().replace(/^#+/, '').trim()
  if (!cleaned) return

  if (props.book) {
    if (existingTags.value.some((t) => t.name.toLowerCase() === cleaned.toLowerCase())) {
      toast.info(`标签 #${cleaned} 已存在`)
      return
    }
    creatingTag.value = true
    try {
      const created = await apiFetch<TagItem>(`/api/v1/books/${props.book.id}/tags`, {
        method: 'POST',
        body: { name: cleaned, color: newTagColor.value },
      })
      existingTags.value = [...existingTags.value, created]
      newTagName.value = ''
      tagsChanged.value = true
      toast.success(`已新增标签 #${created.name}`)
    } catch (err) {
      toast.error(err instanceof Error ? err.message : '新增标签失败')
    } finally {
      creatingTag.value = false
    }
    return
  }

  if (draftTags.value.some((t) => t.name.toLowerCase() === cleaned.toLowerCase())) {
    toast.info(`标签 #${cleaned} 已添加`)
    return
  }
  draftTags.value = [...draftTags.value, { name: cleaned, color: newTagColor.value }]
  newTagName.value = ''
}

const removeDraftTag = (tagName: string) => {
  draftTags.value = draftTags.value.filter((t) => t.name !== tagName)
}

const startEditTag = (tag: TagItem) => {
  editingTagId.value = tag.id
  editTagName.value = tag.name
  editTagColor.value = tag.color || PRESET_COLORS[0]!
}

const saveEditTag = async (tag: TagItem) => {
  if (!props.book) return
  const cleaned = editTagName.value.trim().replace(/^#+/, '').trim()
  if (!cleaned) return
  savingTagId.value = tag.id
  try {
    const updated = await apiFetch<TagItem>(`/api/v1/books/${props.book.id}/tags/${tag.id}`, {
      method: 'PATCH',
      body: { name: cleaned, color: editTagColor.value },
    })
    existingTags.value = existingTags.value.map((t) => (t.id === updated.id ? updated : t))
    editingTagId.value = null
    tagsChanged.value = true
    toast.success('标签已更新')
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '更新标签失败')
  } finally {
    savingTagId.value = null
  }
}

const removeExistingTag = async (tag: TagItem) => {
  if (!props.book) return
  if (!window.confirm(`确定删除标签「#${tag.name}」吗？删除后不会删除事件本身。`)) return
  try {
    await apiFetch(`/api/v1/books/${props.book.id}/tags/${tag.id}`, { method: 'DELETE' })
    existingTags.value = existingTags.value.filter((t) => t.id !== tag.id)
    if (editingTagId.value === tag.id) editingTagId.value = null
    tagsChanged.value = true
    toast.success('标签已删除')
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '删除标签失败')
  }
}

const syncForm = () => {
  revokeObjectUrl()
  coverFile.value = null
  removeExistingCover.value = false
  newTagName.value = ''
  newTagColor.value = PRESET_COLORS[0]!
  editingTagId.value = null
  draftTags.value = []
  tagsChanged.value = false
  if (props.book) {
    name.value = props.book.name
    description.value = props.book.description || ''
    coverColor.value = props.book.cover_color || PRESET_COLORS[0]!
    void loadBookTags(props.book.id)
  } else {
    name.value = ''
    description.value = ''
    coverColor.value = PRESET_COLORS[0]!
    existingTags.value = []
  }
}

watch(
  () => [props.open, props.book?.id] as const,
  ([isOpen]) => {
    if (isOpen) {
      syncForm()
    }
  },
  { immediate: true },
)

onUnmounted(() => {
  revokeObjectUrl()
})

const triggerFilePicker = () => {
  fileInputRef.value?.click()
}

const onCoverFileChange = (ev: Event) => {
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) {
    toast.error('请选择图片文件作为封面')
    return
  }
  revokeObjectUrl()
  coverFile.value = file
  coverObjectUrl.value = URL.createObjectURL(file)
  removeExistingCover.value = false
}

const clearCover = () => {
  revokeObjectUrl()
  coverFile.value = null
  removeExistingCover.value = true
}

const handleClose = () => {
  if (submitting.value) return
  if (tagsChanged.value && props.book) {
    void refreshBooks()
    emit('saved', props.book)
  }
  emit('update:open', false)
  emit('close')
}

const handleSubmit = async () => {
  const trimmedName = name.value.trim()
  if (!trimmedName || submitting.value) return

  submitting.value = true
  try {
    let savedBook: EventBookItem

    if (props.book) {
      savedBook = await apiFetch<EventBookItem>(`/api/v1/books/${props.book.id}`, {
        method: 'PATCH',
        body: {
          name: trimmedName,
          description: description.value.trim(),
          cover_color: coverColor.value,
        },
      })
      if (coverFile.value) {
        const fd = new FormData()
        fd.append('file', coverFile.value)
        savedBook = await apiUpload<EventBookItem>(`/api/v1/books/${props.book.id}/cover`, fd)
      } else if (removeExistingCover.value && (props.book.cover_url || props.book.cover_thumb_url)) {
        savedBook = await apiFetch<EventBookItem>(`/api/v1/books/${props.book.id}/cover`, {
          method: 'DELETE',
        })
      }
      toast.success('事件簿已更新')
    } else {
      savedBook = await apiFetch<EventBookItem>('/api/v1/books', {
        method: 'POST',
        body: {
          name: trimmedName,
          description: description.value.trim(),
          cover_color: coverColor.value,
        },
      })
      if (coverFile.value) {
        const fd = new FormData()
        fd.append('file', coverFile.value)
        try {
          savedBook = await apiUpload<EventBookItem>(`/api/v1/books/${savedBook.id}/cover`, fd)
        } catch (coverErr) {
          toast.info(
            coverErr instanceof Error
              ? `事件簿已创建，但封面上传失败：${coverErr.message}`
              : '事件簿已创建，但封面上传失败',
          )
        }
      }
      if (draftTags.value.length > 0) {
        await Promise.allSettled(
          draftTags.value.map((t) =>
            apiFetch(`/api/v1/books/${savedBook.id}/tags`, {
              method: 'POST',
              body: { name: t.name, color: t.color },
            }),
          ),
        )
      }
      toast.success('事件簿已创建')
    }

    await refreshBooks()
    emit('saved', savedBook)
    emit('update:open', false)
    emit('close')
  } catch (err) {
    toast.error(err instanceof Error ? err.message : '保存事件簿失败')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.book-modal {
  max-width: 540px;
}

.book-preview-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
}

.preview-cover {
  width: 52px;
  height: 52px;
  border-radius: 12px;
  font-size: 20px;
}

.preview-info {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  flex: 1;
}

.preview-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-1);
}

.preview-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.color-swatches {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.color-swatch {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  border: 2px solid transparent;
  cursor: pointer;
  display: grid;
  place-items: center;
  transition: transform 0.12s ease, box-shadow 0.12s ease;
}

.color-swatch:hover {
  transform: scale(1.06);
}

.color-swatch.active {
  box-shadow: 0 0 0 2px var(--bg-surface), 0 0 0 4px var(--ink-1);
}

.swatch-check {
  color: #FFFFFF;
  font-size: 12px;
  font-weight: 700;
}

.tag-add-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.tag-name-input {
  flex: 1;
  min-width: 170px;
}

.tag-color-mini {
  display: flex;
  align-items: center;
  gap: 4px;
}

.mini-dot {
  appearance: none;
  border: 2px solid transparent;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  cursor: pointer;
  flex-shrink: 0;
  transition: transform 0.12s ease;
}

.mini-dot.active {
  border-color: var(--ink-1);
  transform: scale(1.12);
}

.mini-dot.static {
  width: 8px;
  height: 8px;
  border: none;
  cursor: default;
}

.tag-empty-hint {
  font-size: 12px;
  color: var(--ink-3);
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--bg-subtle);
  border: 1px dashed var(--line-strong);
  text-align: center;
}

.book-tag-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 210px;
  overflow-y: auto;
}

.book-tag-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 8px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  flex-wrap: wrap;
}

.book-tag-info {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.book-tag-name {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ink-1);
}

.tag-ai-pill {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.book-tag-cnt {
  font-size: 11px;
  color: var(--ink-3);
}

.book-tag-edit {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  flex-wrap: wrap;
}

.tag-edit-input {
  width: 132px;
  padding: 4px 8px;
  font-size: 12px;
}

.book-tag-ops {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.draft-tag-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.draft-tag-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border-radius: 999px;
  background: var(--bg-subtle);
  border: 1px solid var(--line-strong);
  font-size: 12px;
  color: var(--ink-1);
}

.draft-tag-x {
  border: none;
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;
  font-size: 13px;
  line-height: 1;
  padding: 0 1px;
}

.draft-tag-x:hover {
  color: var(--red);
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
}

@media (max-width: 640px) {
  .book-modal {
    max-width: 100%;
  }

  .tag-add-row {
    flex-direction: column;
    align-items: stretch;
  }

  .tag-name-input {
    width: 100%;
    min-width: 0;
  }

  .book-tag-edit {
    width: 100%;
  }

  .tag-edit-input {
    flex: 1;
    width: auto;
  }
}
</style>
