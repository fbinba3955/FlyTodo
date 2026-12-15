<template>
  <Teleport to="body">
    <Transition name="lightbox-fade">
      <div
        v-if="open && currentImage"
        class="lightbox-backdrop"
        role="dialog"
        aria-modal="true"
        aria-label="原图预览"
        @click.self="handleClose"
      >
        <div class="lightbox-topbar">
          <div class="lightbox-meta">
            <span class="lightbox-counter mono">{{ activeIndex + 1 }} / {{ images.length }}</span>
            <span v-if="currentImage.original_filename" class="lightbox-filename truncate">
              {{ currentImage.original_filename }}
            </span>
            <span
              v-if="currentImage.width && currentImage.height"
              class="lightbox-dims mono"
            >
              {{ currentImage.width }} × {{ currentImage.height }}
            </span>
          </div>

          <div class="lightbox-actions">
            <a
              :href="currentOriginalUrl"
              :download="currentImage.original_filename || 'image'"
              target="_blank"
              rel="noopener noreferrer"
              class="lightbox-btn"
            >
              下载原图
            </a>
            <button type="button" class="lightbox-btn" aria-label="关闭" @click="handleClose">
              关闭
            </button>
          </div>
        </div>

        <div class="lightbox-stage" @click.self="handleClose">
          <button
            v-if="images.length > 1"
            type="button"
            class="lightbox-nav prev"
            aria-label="上一张"
            @click.stop="prev"
          >
            ‹
          </button>

          <img
            :src="currentOriginalUrl"
            :alt="currentImage.original_filename || '事件原图'"
            class="lightbox-img"
          />

          <button
            v-if="images.length > 1"
            type="button"
            class="lightbox-nav next"
            aria-label="下一张"
            @click.stop="next"
          >
            ›
          </button>
        </div>

        <div v-if="images.length > 1" class="lightbox-thumbs">
          <button
            v-for="(img, idx) in images"
            :key="img.id || idx"
            type="button"
            class="lightbox-thumb"
            :class="{ active: idx === activeIndex }"
            @click="activeIndex = idx"
          >
            <img :src="resolveAssetUrl(img.thumb_url || img.original_url)" :alt="img.original_filename || `图 ${idx + 1}`" />
          </button>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
export interface LightboxImage {
  id?: string
  original_url: string
  thumb_url?: string
  original_filename?: string
  width?: number
  height?: number
}

const props = withDefaults(
  defineProps<{
    open: boolean
    images: LightboxImage[]
    initialIndex?: number
  }>(),
  {
    initialIndex: 0,
  },
)

const emit = defineEmits<{
  close: []
  'update:open': [value: boolean]
}>()

const { resolveAssetUrl } = useApi()

const activeIndex = ref(0)

watch(
  () => [props.open, props.initialIndex, props.images.length] as const,
  ([isOpen, idx, len]) => {
    if (isOpen) {
      activeIndex.value = Math.min(Math.max(idx || 0, 0), Math.max(len - 1, 0))
    }
  },
  { immediate: true },
)

const currentImage = computed(() => props.images[activeIndex.value] || null)
const currentOriginalUrl = computed(() =>
  currentImage.value ? resolveAssetUrl(currentImage.value.original_url) : '',
)

const handleClose = () => {
  emit('update:open', false)
  emit('close')
}

const prev = () => {
  if (props.images.length <= 1) return
  activeIndex.value = (activeIndex.value - 1 + props.images.length) % props.images.length
}

const next = () => {
  if (props.images.length <= 1) return
  activeIndex.value = (activeIndex.value + 1) % props.images.length
}

const onKeydown = (ev: KeyboardEvent) => {
  if (!props.open) return
  if (ev.key === 'Escape') {
    ev.preventDefault()
    handleClose()
  } else if (ev.key === 'ArrowLeft') {
    ev.preventDefault()
    prev()
  } else if (ev.key === 'ArrowRight') {
    ev.preventDefault()
    next()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
})

onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<style scoped>
.lightbox-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1200;
  background: rgba(8, 10, 14, 0.92);
  backdrop-filter: blur(8px);
  display: flex;
  flex-direction: column;
  color: #F3F4F6;
}

.lightbox-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 20px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.lightbox-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  font-size: 12.5px;
}

.lightbox-counter {
  color: #FFFFFF;
  font-weight: 600;
  flex-shrink: 0;
}

.lightbox-filename {
  color: rgba(243, 244, 246, 0.78);
  max-width: 320px;
}

.lightbox-dims {
  color: rgba(243, 244, 246, 0.5);
  font-size: 11.5px;
  flex-shrink: 0;
}

.lightbox-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.lightbox-btn {
  appearance: none;
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: rgba(255, 255, 255, 0.08);
  color: #F3F4F6;
  padding: 6px 12px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  text-decoration: none;
  transition: background-color 0.15s ease;
}

.lightbox-btn:hover {
  background: rgba(255, 255, 255, 0.16);
}

.lightbox-stage {
  position: relative;
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px 64px;
}

.lightbox-img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
  border-radius: 8px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.5);
}

.lightbox-nav {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  width: 40px;
  height: 40px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: rgba(20, 23, 30, 0.72);
  color: #FFFFFF;
  font-size: 22px;
  line-height: 1;
  cursor: pointer;
  display: grid;
  place-items: center;
  transition: background-color 0.15s ease;
}

.lightbox-nav:hover {
  background: rgba(255, 255, 255, 0.2);
}

.lightbox-nav.prev {
  left: 16px;
}

.lightbox-nav.next {
  right: 16px;
}

.lightbox-thumbs {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 12px 20px 16px;
  overflow-x: auto;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.lightbox-thumb {
  width: 56px;
  height: 40px;
  border-radius: 6px;
  overflow: hidden;
  border: 2px solid transparent;
  padding: 0;
  background: rgba(255, 255, 255, 0.08);
  cursor: pointer;
  opacity: 0.6;
  transition: opacity 0.15s ease, border-color 0.15s ease;
  flex-shrink: 0;
}

.lightbox-thumb:hover {
  opacity: 0.9;
}

.lightbox-thumb.active {
  opacity: 1;
  border-color: #60A5FA;
}

.lightbox-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.lightbox-fade-enter-active,
.lightbox-fade-leave-active {
  transition: opacity 0.16s ease;
}

.lightbox-fade-enter-from,
.lightbox-fade-leave-to {
  opacity: 0;
}

@media (max-width: 640px) {
  .lightbox-stage {
    padding: 12px;
  }

  .lightbox-filename,
  .lightbox-dims {
    display: none;
  }
}
</style>
