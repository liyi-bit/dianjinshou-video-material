<script setup lang="ts">
/**
 * 选区松手后弹出的浮层:标为爆点 / AI 解析此区间 / 取消。
 * 定位靠父组件传的 left/top(相对于页面)。
 */
import { Sparkles, Bookmark, X } from 'lucide-vue-next'

const props = defineProps<{
  left: number
  top: number
  startMs: number
  endMs: number
  busy?: boolean
}>()

const emit = defineEmits<{
  (e: 'mark'): void
  (e: 'analyze'): void
  (e: 'cancel'): void
}>()

function formatMs(ms: number): string {
  const s = Math.max(0, ms / 1000)
  const m = Math.floor(s / 60)
  const r = s - m * 60
  return `${String(m).padStart(2, '0')}:${r.toFixed(1).padStart(4, '0')}`
}
</script>

<template>
  <div
    class="sp-root"
    :style="{ left: `${props.left}px`, top: `${props.top}px` }"
    @click.stop
  >
    <div class="sp-head">
      <span class="sp-range">{{ formatMs(props.startMs) }} – {{ formatMs(props.endMs) }}</span>
      <button type="button" class="sp-x" @click="emit('cancel')">
        <X :size="12" :stroke-width="1.5" />
      </button>
    </div>
    <div class="sp-body">
      <button type="button" class="sp-btn sp-btn-primary" :disabled="props.busy" @click="emit('analyze')">
        <Sparkles :size="14" :stroke-width="1.5" />
        AI 解析此区间
      </button>
      <button type="button" class="sp-btn" :disabled="props.busy" @click="emit('mark')">
        <Bookmark :size="14" :stroke-width="1.5" />
        标为爆点
      </button>
    </div>
  </div>
</template>

<style scoped>
.sp-root {
  position: fixed;
  z-index: 900;
  min-width: 220px;
  padding: var(--s-2);
  border-radius: var(--r-md);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  box-shadow: var(--sh-3);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  transform: translate(-50%, -100%);
}
.sp-head {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding-bottom: var(--s-1);
  border-bottom: 1px dashed var(--c-border);
}
.sp-range {
  flex: 1;
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-2);
}
.sp-x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: var(--r-sm);
  color: var(--c-text-3);
}
.sp-x:hover { color: var(--c-text); background: var(--c-bg); }
.sp-body {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}
.sp-btn {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2);
  border-radius: var(--r-sm);
  background: var(--c-surface-2);
  color: var(--c-text);
  font-size: var(--fs-12);
  font-weight: 600;
  transition: background var(--dur-fast) var(--ease-default);
}
.sp-btn:hover:not(:disabled) { background: var(--c-bg); }
.sp-btn-primary {
  background: var(--c-primary);
  color: #fff;
}
.sp-btn-primary:hover:not(:disabled) { background: var(--c-primary-hover); }
.sp-btn:disabled { opacity: 0.5; cursor: not-allowed; }
</style>
