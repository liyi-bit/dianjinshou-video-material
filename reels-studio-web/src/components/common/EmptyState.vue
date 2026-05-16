<!-- reels-studio-web/src/components/common/EmptyState.vue -->
<script setup lang="ts">
import type { Component } from 'vue'

interface Props {
  icon: Component
  title: string
  description?: string
  actionLabel?: string
}
const props = defineProps<Props>()
const emit = defineEmits<{ action: [] }>()
</script>

<template>
  <div class="es">
    <component :is="props.icon" :size="40" :stroke-width="1" class="es__icon" />
    <p class="es__title">{{ props.title }}</p>
    <p v-if="props.description" class="es__desc">{{ props.description }}</p>
    <button v-if="props.actionLabel" class="es__btn" @click="emit('action')">
      {{ props.actionLabel }}
    </button>
  </div>
</template>

<style scoped>
.es {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-top: var(--s-20);
  padding-bottom: var(--s-12);
  gap: var(--s-3);
  text-align: center;
}
.es__icon {
  color: var(--c-text-3);
}
.es__title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
}
.es__desc {
  font-size: var(--fs-14);
  color: var(--c-text-3);
  max-width: 280px;
  margin: 0;
  line-height: 1.5;
}
.es__btn {
  margin-top: var(--s-1);
  height: 30px;
  padding: 0 var(--s-4);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  background: var(--c-surface);
  color: var(--c-text);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
}
.es__btn:hover {
  border-color: var(--c-primary);
  color: var(--c-primary);
  background: var(--c-primary-bg);
}
</style>
