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
import type { EventBookItem } from '~/types/api'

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

const syncForm = () => {
  revokeObjectUrl()
  coverFile.value = null
  removeExistingCover.value = false
  if (props.book) {
    name.value = props.book.name
    description.value = props.book.description || ''
    coverColor.value = props.book.cover_color || PRESET_COLORS[0]!
  } else {
    name.value = ''
    description.value = ''
    coverColor.value = PRESET_COLORS[0]!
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
  max-width: 460px;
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

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
}
</style>
