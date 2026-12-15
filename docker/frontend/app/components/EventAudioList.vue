<template>
  <div v-if="audios.length > 0 || editable" class="audio-section" :class="{ compact }">
    <div v-if="editable" class="audio-head">
      <span class="audio-head-title">音频附件 ({{ audios.length }}/5)</span>
      <button
        type="button"
        class="btn-text audio-add-btn"
        :disabled="uploading || audios.length >= 5"
        @click="triggerAudioPicker"
      >
        {{ uploading ? '上传中...' : '+ 追加音频' }}
      </button>
      <input
        ref="audioInputRef"
        type="file"
        accept="audio/*,.mp3,.wav,.m4a,.aac,.ogg,.oga,.opus,.webm,.flac,.amr"
        multiple
        class="sr-only"
        @change="onFileChange"
      />
    </div>

    <div v-if="audios.length === 0 && editable" class="audio-empty">
      暂无音频附件
    </div>

    <div v-else class="audio-list">
      <div v-for="aud in audios" :key="aud.id" class="audio-card">
        <div class="audio-card-top">
          <div class="audio-info">
            <span class="audio-icon" aria-hidden="true">♪</span>
            <span class="audio-name" :title="aud.original_filename">{{ aud.original_filename || '音频附件' }}</span>
            <span class="audio-size mono">{{ formatBytes(aud.file_size) }}</span>
          </div>
          <div class="audio-actions">
            <a
              :href="resolveAssetUrl(aud.audio_url)"
              :download="aud.original_filename || 'audio'"
              target="_blank"
              rel="noopener noreferrer"
              class="btn-text btn-sm"
            >
              下载
            </a>
            <button
              v-if="editable"
              type="button"
              class="btn-text btn-sm danger"
              :disabled="deletingId === aud.id"
              @click="emit('delete', aud.id)"
            >
              {{ deletingId === aud.id ? '删除中' : '删除' }}
            </button>
          </div>
        </div>
        <audio
          class="audio-player"
          controls
          preload="metadata"
          :src="resolveAssetUrl(aud.audio_url)"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { EventAudioItem } from '~/types/api'

withDefaults(
  defineProps<{
    audios: EventAudioItem[]
    editable?: boolean
    uploading?: boolean
    deletingId?: string | null
    compact?: boolean
  }>(),
  {
    editable: false,
    uploading: false,
    deletingId: null,
    compact: false,
  },
)

const emit = defineEmits<{
  upload: [files: File[]]
  delete: [audioId: string]
}>()

const { resolveAssetUrl } = useApi()
const audioInputRef = ref<HTMLInputElement | null>(null)

const triggerAudioPicker = () => audioInputRef.value?.click()

const onFileChange = (ev: Event) => {
  const input = ev.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  if (files.length > 0) emit('upload', files)
}

const formatBytes = (bytes: number): string => {
  if (!bytes || bytes <= 0) return '0 B'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
</script>

<style scoped>
.audio-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.audio-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.audio-head-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.audio-add-btn {
  color: var(--accent-blue);
  font-size: 12px;
}

.audio-empty {
  font-size: 12px;
  color: var(--ink-3);
  padding: 6px 0;
}

.audio-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.audio-card {
  padding: 8px 10px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: var(--bg-subtle);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.audio-section.compact .audio-card {
  max-width: 440px;
}

.audio-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.audio-info {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.audio-icon {
  color: var(--accent-blue);
  font-size: 13px;
  flex-shrink: 0;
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
  font-size: 11px;
  color: var(--ink-3);
  flex-shrink: 0;
}

.audio-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.audio-player {
  width: 100%;
  height: 32px;
  border-radius: 6px;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
}
</style>
