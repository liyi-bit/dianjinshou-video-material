<script setup lang="ts">
/**
 * ContextDrawer · 右侧上下文抽屉
 *
 * 当前只保留"文档统计"tab。"素材搜索"和"AI 助手"入口已下线。
 * emit('insertAsset') 声明保留给未来扩展(父组件仍订阅,不影响构建)。
 */
import { ref } from 'vue'
import { ChevronLeft, ChevronRight, Info } from 'lucide-vue-next'
import type { AssetRefAttrs } from '../editor/AssetRefNode'

defineProps<{
  shotCount: number
  wordCount: number
}>()

defineEmits<{
  insertAsset: [attrs: AssetRefAttrs]
}>()

const expanded = ref(false)

function toggle() {
  expanded.value = !expanded.value
}
</script>

<template>
  <aside class="ctxd" :class="{ 'ctxd--expanded': expanded }">
    <!-- 折叠状态 · 纯 icon rail -->
    <nav class="ctxd-rail">
      <button
        class="ctxd-rail-btn"
        :class="{ 'ctxd-rail-btn--active': expanded }"
        title="文档统计"
        @click="toggle()"
      >
        <Info :size="15" :stroke-width="1.5" />
      </button>
      <div class="ctxd-rail-spacer" />
      <button class="ctxd-rail-btn" title="折叠 / 展开" @click="toggle()">
        <ChevronLeft v-if="!expanded" :size="13" :stroke-width="1.5" />
        <ChevronRight v-else :size="13" :stroke-width="1.5" />
      </button>
    </nav>

    <!-- 展开内容 · 仅保留"文档统计" -->
    <div v-if="expanded" class="ctxd-body">
      <section class="ctxd-sec">
        <h4 class="ctxd-sec-title">文档统计</h4>
        <div class="ctxd-stats">
          <div class="ctxd-stat">
            <span class="ctxd-stat-val">{{ shotCount }}</span>
            <span class="ctxd-stat-lbl">分镜</span>
          </div>
          <div class="ctxd-stat">
            <span class="ctxd-stat-val">{{ wordCount }}</span>
            <span class="ctxd-stat-lbl">已保存字数</span>
          </div>
        </div>
      </section>
    </div>
  </aside>
</template>

<style scoped>
.ctxd {
  display: flex;
  flex-shrink: 0;
  height: 100%;
  background: var(--c-surface);
  border-left: 1px solid var(--c-border);
  width: 48px;
  transition: width var(--dur-default) var(--ease-default);
  overflow: hidden;
}

.ctxd--expanded {
  width: 320px;
}

.ctxd-rail {
  width: 48px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: var(--s-2) 0;
  border-right: 1px solid var(--c-border);
}

.ctxd-rail-spacer {
  flex: 1;
}

.ctxd-rail-btn {
  width: 48px;
  height: 36px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.ctxd-rail-btn:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}

.ctxd-rail-btn--active {
  color: var(--c-primary);
  background: var(--c-primary-bg);
}

.ctxd-body {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  padding: var(--s-4);
}

.ctxd-sec {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.ctxd-sec-title {
  margin: 0;
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

.ctxd-stats {
  display: flex;
  gap: var(--s-4);
}

.ctxd-stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.ctxd-stat-val {
  font-size: var(--fs-19);
  font-weight: 700;
  color: var(--c-text);
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.ctxd-stat-lbl {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.ctxd-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-style: italic;
  margin: 0;
}
</style>
