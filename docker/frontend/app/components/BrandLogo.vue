<template>
  <img
    src="/favicon.svg"
    alt="FlyTodo"
    class="brand-logo-img"
    :width="size"
    :height="size"
    :style="{ width: `${size}px`, height: `${size}px` }"
  />
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    size?: number
  }>(),
  {
    size: 26,
  },
)
</script>

<style scoped>
.brand-logo-img {
  display: block;
  flex-shrink: 0;
  user-select: none;
}
</style>
