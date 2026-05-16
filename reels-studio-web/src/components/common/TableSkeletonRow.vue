<!-- reels-studio-web/src/components/common/TableSkeletonRow.vue -->
<script setup lang="ts">
interface Props {
  /** 与真实表格 grid-template-columns 对应的列宽数组，如 ['1fr','110px','100px','96px','100px','80px'] */
  columns: string[]
  /** 渲染几行占位，默认 6 */
  rows?: number
}
const props = withDefaults(defineProps<Props>(), { rows: 6 })

const gridCols = props.columns.join(' ')

/** 通过列下标 + 行下标计算块宽，避免机械感 */
function blockWidth(col: number, row: number): string {
  const ws = ['72%', '85%', '60%', '78%', '65%', '82%', '70%']
  return ws[(col * 3 + row) % ws.length]
}
</script>

<template>
  <div
    v-for="r in rows"
    :key="r"
    class="sk-row"
    :style="{ gridTemplateColumns: gridCols }"
  >
    <div v-for="(_, c) in columns" :key="c" class="sk-cell">
      <div class="sk-block" :style="{ width: blockWidth(c, r) }" />
    </div>
  </div>
</template>

<style scoped>
.sk-row {
  display: grid;
  gap: var(--s-3);
  padding: 0 var(--s-5);
  height: 44px;
  align-items: center;
  border-bottom: 1px solid var(--c-border-soft);
}
.sk-cell {
  min-width: 0;
}
.sk-block {
  height: 14px;
  border-radius: var(--r-sm);
  background: linear-gradient(
    90deg,
    var(--c-border) 0%,
    var(--c-surface-2) 50%,
    var(--c-border) 100%
  );
  background-size: 400px 100%;
  animation: sk-shimmer 1.4s ease-in-out infinite;
}
@keyframes sk-shimmer {
  0%   { background-position: -400px 0; }
  100% { background-position:  400px 0; }
}
</style>
