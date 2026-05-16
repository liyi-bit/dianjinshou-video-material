<script setup lang="ts">
/**
 * ScriptViewerPage · 只读脚本查看页
 *
 * 路由: /script/view/:id  name: script-view
 * 布局: TopBar(← 返回 | 标题 | 状态 badge) + 两栏(StoryboardRail | ScriptEditorCore)
 *       + BottomStatusBar
 * 不包含: 编辑/保存/自动保存/版本历史/提交审核/ContextDrawer
 */
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery } from '@tanstack/vue-query'
import { ArrowLeft, AlertCircle } from 'lucide-vue-next'
import { getScript } from '@/api/script'
import { shotsToTiptapDoc } from './editor/shotConverter'
import type { ShotOutlineItem } from './editor/shotConverter'
import { STATUS_LABELS } from '@/types/script'
import ScriptEditorCore from './editor/ScriptEditorCore.vue'
import StoryboardRail from './panels/StoryboardRail.vue'
import BottomStatusBar from './panels/BottomStatusBar.vue'
import { useToast } from '@/composables/useToast'

const route = useRoute()
const router = useRouter()
const toast = useToast()

onMounted(() => {
  if (route.query.redirectfrom === 'editor') {
    toast.warning('您没有编辑权限，已切换到查看模式')
  }
})
const scriptId = computed(() => Number(route.params.id))

const {
  data: scriptData,
  isLoading,
  isError,
  error: loadError,
  refetch,
} = useQuery({
  queryKey: computed(() => ['script', scriptId.value]),
  queryFn:  () => getScript(scriptId.value).then((r) => r.data.data),
  enabled:  computed(() => scriptId.value > 0),
})

const editorRef        = ref<InstanceType<typeof ScriptEditorCore> | null>(null)
const initialTiptapDoc = ref<object | null>(null)
const outlineItems     = ref<ShotOutlineItem[]>([])

watch(
  scriptData,
  (data) => {
    if (!data) return
    initialTiptapDoc.value = shotsToTiptapDoc(data.shots, data.shotPreviews)
  },
  { immediate: true },
)

const statusBadgeClass = computed(() => {
  const map: Record<string, string> = {
    draft: 'badge-draft',
    pending_review: 'badge-warning',
    in_review: 'badge-info',
    approved: 'badge-success',
    conditional: 'badge-warning',
    rejected: 'badge-danger',
  }
  return map[scriptData.value?.status ?? ''] ?? 'badge-draft'
})

function handleOutlineChange(items: ShotOutlineItem[]) {
  outlineItems.value = items
}

function scrollToShot(order: number) {
  const ed = editorRef.value?.getEditor()
  if (!ed) return
  let targetPos: number | null = null
  ed.state.doc.descendants((node, pos) => {
    if (targetPos !== null) return false
    if (node.type.name === 'shotCard' && node.attrs.order === order) {
      targetPos = pos + 1
      return false
    }
    return true
  })
  if (targetPos !== null) {
    ed.chain().setTextSelection(targetPos).run()
  }
}

function goBack() {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.push({ name: 'script' })
  }
}
</script>

<template>
  <div class="svp">

    <!-- 全屏加载 -->
    <div v-if="isLoading" class="svp-center">
      <span class="svp-spinner" />
      <span>加载脚本...</span>
    </div>

    <!-- 全屏错误 -->
    <div v-else-if="isError" class="svp-center svp-center--error">
      <AlertCircle :size="32" :stroke-width="1.5" />
      <p>加载失败：{{ (loadError as Error)?.message || '未知错误' }}</p>
      <button class="btn-secondary" @click="refetch()">重试</button>
    </div>

    <!-- 正常页面 -->
    <template v-else-if="scriptData">

      <!-- 顶部栏 -->
      <header class="svp-topbar">
        <button class="svp-back" @click="goBack">
          <ArrowLeft :size="15" :stroke-width="1.5" />
          <span>返回</span>
        </button>
        <div class="svp-title-area">
          <h1 class="svp-title">{{ scriptData.title }}</h1>
          <span class="svp-badge" :class="statusBadgeClass">
            {{ STATUS_LABELS[scriptData.status] }}
          </span>
        </div>
      </header>

      <!-- 两栏主体 -->
      <div class="svp-body">
        <StoryboardRail :items="outlineItems" @pick="scrollToShot" />
        <main class="svp-main">
          <ScriptEditorCore
            ref="editorRef"
            :initial-content="initialTiptapDoc"
            :readonly="true"
            @outline-change="handleOutlineChange"
          />
        </main>
      </div>

      <!-- 底部状态条 -->
      <BottomStatusBar
        :items="outlineItems"
        :saved-word-count="scriptData.wordCount"
        :target-duration="null"
      />

    </template>
  </div>
</template>

<style scoped>
.svp {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--c-bg);
  overflow: hidden;
}

.svp-center {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-3);
  color: var(--c-text-2);
  font-size: var(--fs-14);
}
.svp-center--error { color: var(--c-danger); }

.svp-spinner {
  width: 24px;
  height: 24px;
  border: 2px solid var(--c-border);
  border-top-color: var(--c-primary);
  border-radius: 50%;
  animation: svp-spin 0.8s linear infinite;
}
@keyframes svp-spin { to { transform: rotate(360deg); } }

/* ── Top bar ── */
.svp-topbar {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  height: 44px;
  padding: 0 var(--s-4);
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
  flex-shrink: 0;
}

.svp-back {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  border: none;
  background: transparent;
  color: var(--c-text-2);
  font-size: var(--fs-13);
  cursor: pointer;
  border-radius: var(--r-md);
  transition: all var(--dur-fast);
  flex-shrink: 0;
}
.svp-back:hover { background: var(--c-overlay-soft); color: var(--c-text); }

.svp-title-area {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  flex: 1;
  min-width: 0;
}

.svp-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 480px;
}

.svp-badge {
  display: inline-flex;
  align-items: center;
  padding: 2px var(--s-2);
  border-radius: 999px;
  font-size: var(--fs-11);
  font-weight: 600;
  white-space: nowrap;
  flex-shrink: 0;
}
.badge-draft   { background: var(--c-overlay-medium); color: var(--c-text-2); }
.badge-warning { background: var(--c-warning-bg);     color: var(--c-warning); }
.badge-info    { background: rgba(90,200,250,.10);    color: var(--c-info); }
.badge-success { background: var(--c-success-bg);     color: var(--c-success); }
.badge-danger  { background: var(--c-danger-bg);      color: var(--c-danger); }

/* ── Body ── */
.svp-body {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.svp-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
</style>
