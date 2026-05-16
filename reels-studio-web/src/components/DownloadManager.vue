<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Download, X, RotateCcw, ChevronDown, CheckCircle, AlertCircle } from 'lucide-vue-next'
import {
  useDownloadManagerStore,
  formatBytes,
} from '@/stores/downloadManager'

const store = useDownloadManagerStore()
const expanded = ref(false)

// 有新任务时自动展开
watch(
  () => store.activeCount,
  (n, old) => { if (n > old) expanded.value = true },
)

// 全部完成后 6s 自动收起（留足时间让用户看到完成状态）
watch(
  () => store.activeCount,
  (n) => {
    if (n === 0 && store.hasAny) {
      setTimeout(() => { expanded.value = false }, 6000)
    }
  },
)

const doneCount = computed(() => store.tasks.filter(t => t.status === 'done').length)
const hasFinished = computed(() =>
  store.tasks.some(t => t.status === 'done' || t.status === 'error' || t.status === 'cancelled' || t.status === 'external'),
)


</script>

<template>
  <Teleport to="body">
    <div v-if="store.hasAny" class="dm-wrap">

      <!-- 收起态：浮动胶囊按钮 -->
      <button v-if="!expanded" class="dm-pill" @click="expanded = true">
        <Download :size="14" :stroke-width="1.5" />
        <span class="dm-pill-label">
          {{ store.activeCount > 0 ? `下载中 ${store.activeCount}` : `已完成 ${doneCount}` }}
        </span>
        <span v-if="store.activeCount > 0" class="dm-pill-dot" />
      </button>

      <!-- 展开态：浮动面板 -->
      <div v-else class="dm-panel">
        <!-- 面板头 -->
        <div class="dm-head">
          <div class="dm-head-left">
            <Download :size="14" :stroke-width="1.5" />
            <span>下载管理</span>
            <span v-if="store.activeCount > 0" class="dm-badge">{{ store.activeCount }}</span>
          </div>
          <div class="dm-head-right">
            <button v-if="hasFinished" class="dm-action-btn" title="清除已完成" @click="store.clearCompleted">
              清除
            </button>
            <button class="dm-icon-btn" title="收起" @click="expanded = false">
              <ChevronDown :size="14" :stroke-width="1.5" />
            </button>
          </div>
        </div>

        <!-- 任务列表 -->
        <div class="dm-list">
          <div
            v-for="task in [...store.tasks].reverse()"
            :key="task.id"
            class="dm-item"
            :class="`dm-item--${task.status}`"
          >
            <!-- 文件名 + 状态图标 -->
            <div class="dm-item-top">
              <span class="dm-filename" :title="task.filename">{{ task.filename }}</span>
              <div class="dm-item-actions">
                <!-- 下载中：取消 -->
                <button
                  v-if="task.status === 'downloading' || task.status === 'pending'"
                  class="dm-icon-btn dm-icon-btn--sm"
                  title="取消"
                  @click="store.cancelDownload(task.id)"
                >
                  <X :size="12" :stroke-width="2" />
                </button>
                <!-- 失败：重试 -->
                <button
                  v-else-if="task.status === 'error'"
                  class="dm-icon-btn dm-icon-btn--sm"
                  title="重试"
                  @click="store.retryDownload(task.id)"
                >
                  <RotateCcw :size="12" :stroke-width="2" />
                </button>
                <!-- 完成/取消/外部：移除 -->
                <button
                  v-else
                  class="dm-icon-btn dm-icon-btn--sm"
                  title="移除"
                  @click="store.remove(task.id)"
                >
                  <X :size="12" :stroke-width="2" />
                </button>
              </div>
            </div>

            <!-- 下载中 / 等待中 -->
            <div
              v-if="task.status === 'downloading' || task.status === 'pending'"
              class="dm-status-row dm-status--loading"
            >
              <span class="dm-loading-dot" />
              <span>{{ task.status === 'pending' ? '等待中' : '下载中' }}</span>
            </div>

            <!-- 完成态 -->
            <div v-else-if="task.status === 'done'" class="dm-status-row dm-status--done">
              <CheckCircle :size="13" :stroke-width="2" />
              <span>已保存 · {{ formatBytes(task.loaded) }}</span>
            </div>

            <!-- 错误态(含 CORS/非直链降级) -->
            <div
              v-else-if="task.status === 'error' || task.status === 'external'"
              class="dm-status-row dm-status--error"
            >
              <AlertCircle :size="12" :stroke-width="2" />
              <span>{{ task.error ?? '下载失败' }}</span>
            </div>

            <!-- 取消态 -->
            <div v-else-if="task.status === 'cancelled'" class="dm-status-row dm-status--cancel">
              <span>已取消</span>
            </div>
          </div>
        </div>
      </div>

    </div>
  </Teleport>
</template>

<style scoped>
.dm-wrap {
  position: fixed;
  bottom: 24px;
  right: 24px;
  z-index: 500;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: var(--s-2);
}

/* ── 收起胶囊 ── */
.dm-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  background: var(--c-text);
  color: var(--c-surface);
  border: none;
  border-radius: 999px;
  font-size: var(--fs-12);
  font-weight: 500;
  cursor: pointer;
  box-shadow: var(--sh-4);
  transition: opacity var(--dur-fast);
}
.dm-pill:hover { opacity: 0.88; }

.dm-pill-label { letter-spacing: 0.01em; }

.dm-pill-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--c-success);
  animation: dm-pulse 1.6s ease-in-out infinite;
}

/* ── 展开面板 ── */
.dm-panel {
  width: 320px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg, 12px);
  box-shadow: var(--sh-4);
  overflow: hidden;
}

.dm-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px var(--s-4);
  border-bottom: 1px solid var(--c-border);
  background: var(--c-surface-2);
}

.dm-head-left {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}

.dm-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-11);
  font-weight: 600;
}

.dm-head-right {
  display: flex;
  align-items: center;
  gap: var(--s-1);
}

.dm-action-btn {
  padding: 2px var(--s-2);
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-2);
  background: transparent;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  cursor: pointer;
  font-family: inherit;
  transition: all var(--dur-fast);
}
.dm-action-btn:hover {
  border-color: var(--c-text-3);
  color: var(--c-text);
}

.dm-icon-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: var(--r-sm);
  border: none;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  transition: all var(--dur-fast);
}
.dm-icon-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}
.dm-icon-btn--sm { width: 20px; height: 20px; }

/* ── 任务列表 ── */
.dm-list {
  max-height: 320px;
  overflow-y: auto;
  padding: var(--s-2) 0;
  display: flex;
  flex-direction: column;
}

.dm-item {
  padding: var(--s-2) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: 5px;
  transition: background var(--dur-fast);
}
.dm-item:hover { background: var(--c-surface-2); }
.dm-item + .dm-item {
  border-top: 1px solid var(--c-border);
}

.dm-item-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-2);
}

.dm-filename {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex: 1;
  min-width: 0;
}

.dm-item-actions { flex-shrink: 0; }

/* ── 状态行 ── */
.dm-status-row {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: var(--fs-11);
}
.dm-status--done   {
  color: var(--c-success);
  font-weight: 500;
}
.dm-status--error  { color: var(--c-danger); }
.dm-status--cancel { color: var(--c-text-3); }

.dm-status--loading {
  color: var(--c-text-2);
}

.dm-loading-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--c-primary);
  animation: dm-pulse 1.6s ease-in-out infinite;
}

/* ── 动画 ── */
@keyframes dm-pulse {
  0%, 100% { opacity: 1; transform: scale(1); }
  50%       { opacity: 0.5; transform: scale(0.75); }
}
</style>
