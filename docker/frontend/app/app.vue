<template>
  <div class="app-root">
    <NuxtPage />

    <div class="toast-stack" aria-live="polite">
      <TransitionGroup name="toast">
        <div
          v-for="item in toasts"
          :key="item.id"
          class="toast-item"
          :class="item.type"
          role="status"
          @click="dismiss(item.id)"
        >
          <span class="toast-dot" />
          <span class="toast-text">{{ item.message }}</span>
        </div>
      </TransitionGroup>
    </div>
  </div>
</template>

<script setup lang="ts">
const { initTheme } = useTheme()
const { toasts, dismiss } = useToast()

if (import.meta.client) {
  initTheme()
}

onMounted(() => {
  initTheme()
})
</script>

<style scoped>
.app-root {
  min-height: 100vh;
}

.toast-stack {
  position: fixed;
  right: 20px;
  bottom: 20px;
  z-index: 1500;
  display: flex;
  flex-direction: column;
  gap: 8px;
  pointer-events: none;
  max-width: min(360px, calc(100vw - 32px));
}

.toast-item {
  pointer-events: auto;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 14px;
  border-radius: 10px;
  background: var(--bg-surface);
  border: 1px solid var(--line-strong);
  box-shadow: var(--shadow-modal);
  color: var(--ink-1);
  font-size: 12.5px;
  line-height: 1.45;
  cursor: pointer;
}

.toast-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
  background: var(--accent-blue);
}

.toast-item.success .toast-dot {
  background: var(--green);
}

.toast-item.error .toast-dot {
  background: var(--red);
}

.toast-item.info .toast-dot {
  background: var(--accent-blue);
}

.toast-enter-active,
.toast-leave-active {
  transition: all 0.18s ease;
}

.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translateY(8px);
}
</style>
