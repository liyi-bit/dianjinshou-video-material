<!-- reels-studio-web/src/components/common/TableRowActions.vue -->
<script setup lang="ts">
import type { Component } from 'vue'

export interface ActionItem {
  id?: string
  label?: string
  icon?: Component
  danger?: boolean
  tooltip?: string
  onClick: () => void
}

interface Props {
  primary?: ActionItem
  /** true 时主按钮用 ghost 样式（蓝色描边），默认 false（实色蓝） */
  ghost?: boolean
  secondary?: ActionItem[]
}
defineProps<Props>()
</script>

<template>
  <div class="tra" @click.stop>
    <button
      v-if="primary"
      class="tra__primary"
      :class="{ 'tra__primary--ghost': ghost }"
      :title="primary.tooltip"
      @click.stop="primary.onClick()"
    >
      <component v-if="primary.icon" :is="primary.icon" :size="13" :stroke-width="1.5" />
      <span v-if="primary.label">{{ primary.label }}</span>
    </button>
    <button
      v-for="(sec, i) in secondary"
      :key="sec.id ?? sec.label ?? i"
      class="tra__sec"
      :class="{ 'tra__sec--danger': sec.danger }"
      :title="sec.tooltip ?? sec.label"
      :aria-label="sec.tooltip ?? sec.label"
      @click.stop="sec.onClick()"
    >
      <component v-if="sec.icon" :is="sec.icon" :size="13" :stroke-width="1.5" />
      <span v-else-if="sec.label">{{ sec.label }}</span>
    </button>
  </div>
</template>

<style scoped>
.tra {
  display: flex;
  align-items: center;
  gap: 6px;
}
/* 主操作 - 实色 */
.tra__primary {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  height: 28px;
  padding: 0 10px;
  border: none;
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
  background: var(--c-primary);
  color: #fff;
}
.tra__primary:hover {
  background: var(--c-primary-hover);
  transform: translateY(-1px);
}
/* 主操作 - ghost */
.tra__primary--ghost {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border: 1px solid color-mix(in srgb, var(--c-primary) 35%, transparent);
}
.tra__primary--ghost:hover {
  background: color-mix(in srgb, var(--c-primary) 18%, transparent);
  transform: translateY(-1px);
}
/* 次操作 - 图标按钮 */
.tra__sec {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: none;
  border-radius: var(--r-sm);
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
  font-size: var(--fs-12);
}
.tra__sec:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}
.tra__sec--danger {
  color: var(--c-danger);
}
.tra__sec--danger:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}
</style>
