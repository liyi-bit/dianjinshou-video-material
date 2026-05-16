<script setup lang="ts">
/**
 * ScriptEditorPage · 分镜式脚本编辑器主页 · TASK-M2-004
 * 原型图 P06
 *
 * 布局:三栏 = 大纲侧栏(240px) | 编辑器(flex-1) | AI 助手(280px,可折叠)
 * Top bar:← 返回 | 脚本标题(点击编辑) | 状态 badge | 保存状态 | 版本历史 | 提交审核
 *
 * 功能清单:
 *   ✅ 加载脚本:GET /v1/scripts/{id}
 *   ✅ TipTap 分镜编辑器(ShotCard + 6 marks + Tab 跳转,来自 spike)
 *   ✅ 自动保存:1500ms debounce · PUT autoSave=true
 *   ✅ 手动保存(⌘S):输入版本号 · PUT autoSave=false + version
 *   ✅ 分镜大纲侧栏:点击跳到对应分镜
 *   ✅ AI 助手面板(占位):素材搜索入口(修订5 U6)
 *   ✅ 版本历史面板:GET /v1/scripts/{id}/versions
 *   ✅ 提交审核:POST /v1/scripts/{id}/submit-review
 *   ✅ 只读模式:status ≠ draft/rejected → 禁止编辑 + 顶部 banner
 */
import { ref, computed, watch, shallowRef, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  ArrowLeft,
  CheckCircle2,
  Clock,
  AlertCircle,
  History,
  Send,
  RotateCcw,
  Eye,
  Plus,
  Film,
  Loader2,
} from 'lucide-vue-next'
import AppDialog from '@/components/primitives/AppDialog.vue'
import AppInput from '@/components/primitives/AppInput.vue'
import SubmitReviewDialog from '@/views/review/SubmitReviewDialog.vue'
import { getScript } from '@/api/script'
import { getAssetDetail } from '@/api/asset'
import { shotsToTiptapDoc } from './editor/shotConverter'
import type { ShotOutlineItem } from './editor/shotConverter'
import type { Shot } from '@/types/script'
import { STATUS_LABELS } from '@/types/script'
import ScriptEditorCore from './editor/ScriptEditorCore.vue'
import StoryboardRail from './panels/StoryboardRail.vue'
import BottomStatusBar from './panels/BottomStatusBar.vue'
import ContextDrawer from './panels/ContextDrawer.vue'
import { useScriptAutoSave } from './hooks/useScriptAutoSave'
import { useToast } from '@/composables/useToast'
import { useScriptVersions } from './hooks/useScriptVersions'
import { useScriptShortcuts } from './hooks/useScriptShortcuts'
import { watchDebounced } from '@vueuse/core'
import { useLibraryStore } from '@/stores/library'
import { listAssets } from '@/api/asset'
import type { AssetListItemDTO } from '@/types/asset'
import type { AssetRefAttrs } from './editor/AssetRefNode'
import dayjs from 'dayjs'

const route       = useRoute()
const router      = useRouter()
const queryClient = useQueryClient()
const toast       = useToast()
const scriptId = computed(() => Number(route.params.id))

// ───────────────────────────────────────────────────────────
// API: 加载脚本
// ───────────────────────────────────────────────────────────
const {
  data: scriptData,
  isLoading,
  isError,
  error: loadError,
  refetch,
} = useQuery({
  queryKey:  computed(() => ['script', scriptId.value]),
  queryFn:   () => getScript(scriptId.value).then((r) => r.data.data),
  enabled:   computed(() => scriptId.value > 0),
})

// ───────────────────────────────────────────────────────────
// 编辑器状态
// ───────────────────────────────────────────────────────────
const editorRef    = ref<InstanceType<typeof ScriptEditorCore> | null>(null)
const currentShots = ref<Shot[]>([])
const currentJson  = shallowRef<object | null>(null)
const liveWordCount = ref(0)
const outlineItems = ref<ShotOutlineItem[]>([])

// 标题编辑
const editingTitle = ref(false)
const titleInput   = ref('')
const titleInputEl = ref<HTMLInputElement | null>(null)

// ─── draft / rejected / conditional 均可编辑(编辑后后端自动回到 draft) ───
const isDraftEditable = computed(() => {
  const s = scriptData.value?.status
  return s === 'draft' || s === 'rejected' || s === 'conditional'
})

// 脚本加载完成后初始化
const initialTiptapDoc = ref<object | null>(null)

const fallbackTitle = computed(() => scriptData.value?.title ?? '')

// ───────────────────────────────────────────────────────────
// 自动保存 (hook)
// ───────────────────────────────────────────────────────────
const {
  saveStatus,
  saveStatusText,
  schedule: scheduleAutoSave,
  saveNow,
  primeFromInitial,
} = useScriptAutoSave({
  scriptId,
  currentJson,
  currentShots,
  titleInput,
  fallbackTitle,
  isDraftEditable,
  onSaveError: (isAutoSave) => {
    if (!isAutoSave) toast.error('保存失败', '脚本保存失败，请检查网络后重试')
  },
})

// ───────────────────────────────────────────────────────────
// 「引用到脚本」query 接收 · ?refAssets=1,2,3
// ───────────────────────────────────────────────────────────
const refAssetsDone = ref(false)
async function handleRefAssetsQuery() {
  if (refAssetsDone.value) return
  const raw = route.query.refAssets
  if (typeof raw !== 'string' || !raw.trim()) return
  const ids = raw
    .split(/[,\s]+/)
    .map((s) => Number(s))
    .filter((n) => Number.isFinite(n) && n > 0)
  if (ids.length === 0) return

  // 清掉 query 避免刷新重复插入（在任何 return 前统一清理）
  router.replace({ query: { ...route.query, refAssets: undefined } }).catch(() => {})

  try {
    if (!isDraftEditable.value) return

    // 等待编辑器 mount 完成
    await nextTick()
    const ed = editorRef.value?.getEditor()
    if (!ed || ed.isDestroyed) return

    // 光标放到首个 shotCard 内部,让 insertAssetRef 找到 shotCardEnd
    let firstShotPos: number | null = null
    ed.state.doc.descendants((node, pos) => {
      if (firstShotPos !== null) return false
      if (node.type.name === 'shotCard') {
        firstShotPos = pos + 1
        return false
      }
      return true
    })
    if (firstShotPos != null) {
      ed.chain().focus().setTextSelection(firstShotPos).run()
    }

    // 逐个拉详情并插入（顺序执行,保证 insertAssetRef 的位置连续）
    let ok = 0
    for (const id of ids) {
      if (ed.isDestroyed) break
      try {
        const res = await getAssetDetail(id)
        const a = res.data.data
        ed.chain()
          .insertAssetRef({
            assetId: a.id,
            assetCode: a.assetId ?? null,
            title: a.title,
            thumbnailUrl: a.thumbnailUrl ?? null,
            duration: a.duration ?? null,
            format: a.format ?? null,
          })
          .run()
        ok++
      } catch {
        /* 单条失败不阻断 */
      }
    }
    if (ok > 0 && !ed.isDestroyed) {
      const json = ed.getJSON()
      currentJson.value = json
    }
  } finally {
    refAssetsDone.value = true
  }
}

watch(scriptData, (data) => {
  if (!data) return
  titleInput.value = data.title
  initialTiptapDoc.value = shotsToTiptapDoc(data.shots, data.shotPreviews)
  primeFromInitial(data.updatedAt)
  // 从素材库「引用到脚本」跳过来时 · 自动把素材作为 AssetRef 插入首个分镜末尾
  void handleRefAssetsQuery()
}, { immediate: true })

function startEditTitle() {
  if (!isDraftEditable.value) return
  editingTitle.value = true
  nextTick(() => titleInputEl.value?.focus())
}

function commitTitle() {
  editingTitle.value = false
  if (currentJson.value) scheduleAutoSave()
}

// ───────────────────────────────────────────────────────────
// 编辑器事件处理
// ───────────────────────────────────────────────────────────
function handleEditorUpdate(payload: { json: object; shots: Shot[] }) {
  currentJson.value  = payload.json
  currentShots.value = payload.shots
  if (isDraftEditable.value) scheduleAutoSave()
}

function handleOutlineChange(items: ShotOutlineItem[]) {
  outlineItems.value = items
}

// ───────────────────────────────────────────────────────────
// 手动保存(⌘S)
// ───────────────────────────────────────────────────────────
const showSaveDialog = ref(false)
const manualVersion  = ref('')

function openManualSave() {
  if (!isDraftEditable.value) return
  manualVersion.value = ''
  showSaveDialog.value = true
}

function confirmManualSave() {
  showSaveDialog.value = false
  saveNow({ version: manualVersion.value.trim() || undefined, autoSave: false })
}

useScriptShortcuts({ onManualSave: openManualSave })

// ───────────────────────────────────────────────────────────
// 大纲 → 滚动到对应分镜
// ───────────────────────────────────────────────────────────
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
    ed.chain().focus().setTextSelection(targetPos).run()
  }
}

// ───────────────────────────────────────────────────────────
// 版本历史 (hook)
// ───────────────────────────────────────────────────────────
const {
  showVersionHistory,
  selectedVersionId,
  restoring,
  versionsData,
  versionsLoading,
  versionDetail,
  versionDetailLoading,
  restoreVersion,
} = useScriptVersions({
  scriptId,
  scriptData: computed(() => scriptData.value),
  isDraftEditable,
  refetchScript: () => refetch(),
})

// ───────────────────────────────────────────────────────────
// 提交审核
// ───────────────────────────────────────────────────────────
const showSubmitDialog = ref(false)

function openSubmitReview() {
  if (!isDraftEditable.value) return
  showSubmitDialog.value = true
}

function onSubmitReviewSuccess() {
  showSubmitDialog.value = false
  refetch()
  queryClient.invalidateQueries({ queryKey: ['scripts'] })
  router.push({ name: 'script' })
}

// ───────────────────────────────────────────────────────────
// 状态 badge class
// ───────────────────────────────────────────────────────────
const statusBadgeClass = computed(() => {
  const s = scriptData.value?.status
  if (!s) return ''
  const map: Record<string, string> = {
    draft:          'badge-draft',
    pending_review: 'badge-warning',
    in_review:      'badge-info',
    approved:       'badge-success',
    conditional:    'badge-info',
    rejected:       'badge-danger',
  }
  return map[s] ?? 'badge-draft'
})

// 跳回脚本列表
function goBack() { router.push({ name: 'script' }) }

// 新增分镜(替代原 ScriptEditorCore 顶部 toolbar 里的按钮)
function insertShot() {
  if (!isDraftEditable.value) return
  editorRef.value?.insertShot()
}

const libraryStore = useLibraryStore()

// ─── ContextDrawer · 素材插入 ───
function onContextInsertAsset(attrs: AssetRefAttrs) {
  const ed = editorRef.value?.getEditor()
  if (!ed || !isDraftEditable.value) return
  ed.chain().focus().insertAssetRef(attrs).run()
}

// ─── 更换素材对话框（监听 spike:replace-asset-ref 全局事件）───
interface ReplaceDetail { pos: number; current: AssetRefAttrs }
const replaceState   = ref<ReplaceDetail | null>(null)
const replaceKeyword = ref('')
const replaceResults = ref<AssetListItemDTO[]>([])
const replaceLoading = ref(false)

watchDebounced(
  replaceKeyword,
  async (kw) => {
    const libId = libraryStore.currentLibraryId
    if (!libId || !kw.trim()) {
      replaceResults.value = []
      return
    }
    replaceLoading.value = true
    try {
      const res = await listAssets({ libraryId: libId, keyword: kw.trim(), page: 1, size: 20, sort: 'createdAt:desc' })
      replaceResults.value = res.data.data?.items ?? []
    } finally {
      replaceLoading.value = false
    }
  },
  { debounce: 400 },
)

function onPickReplacement(asset: AssetListItemDTO) {
  if (!replaceState.value) return
  const ed = editorRef.value?.getEditor()
  if (!ed) return
  ed.chain().replaceAssetRef(replaceState.value.pos, {
    assetId:      asset.id,
    assetCode:    asset.assetId,
    title:        asset.title,
    thumbnailUrl: asset.thumbnailUrl ?? null,
    duration:     asset.duration ?? null,
    format:       asset.format ?? null,
  }).run()
  replaceState.value   = null
  replaceKeyword.value = ''
  replaceResults.value = []
}

function handleReplaceEvent(e: Event) {
  const { pos, current } = (e as CustomEvent<ReplaceDetail>).detail
  replaceState.value   = { pos, current }
  replaceKeyword.value = ''
  replaceResults.value = []
}

// ─── 「关联素材」对话框(监听 reels:pick-asset-ref 全局事件)───
// 和「更换素材」对话框共用一套搜索 UI,只是落地时走 insertAssetRef + 指定位置。
interface PickAssetDetail { shotEndPos: number; shotId: string | null }
const pickState    = ref<PickAssetDetail | null>(null)
const pickKeyword  = ref('')
const pickResults  = ref<AssetListItemDTO[]>([])
const pickLoading  = ref(false)

watchDebounced(
  pickKeyword,
  async (kw) => {
    const libId = libraryStore.currentLibraryId
    if (!libId) {
      pickResults.value = []
      return
    }
    pickLoading.value = true
    try {
      const res = await listAssets({
        libraryId: libId,
        keyword: kw.trim() || undefined,
        page: 1,
        size: 20,
        sort: 'createdAt:desc',
      })
      pickResults.value = res.data.data?.items ?? []
    } finally {
      pickLoading.value = false
    }
  },
  { debounce: 350 },
)

function onPickAssetForShot(asset: AssetListItemDTO) {
  const st = pickState.value
  if (!st) return
  const ed = editorRef.value?.getEditor()
  if (!ed) return
  ed.chain()
    .focus()
    .setTextSelection(st.shotEndPos - 1)  // 把光标落到当前分镜末尾,让 insertAssetRef 找到该 shotCard
    .insertAssetRef({
      assetId:      asset.id,
      assetCode:    asset.assetId,
      title:        asset.title,
      thumbnailUrl: asset.thumbnailUrl ?? null,
      duration:     asset.duration ?? null,
      format:       asset.format ?? null,
    })
    .run()
  pickState.value   = null
  pickKeyword.value = ''
  pickResults.value = []
}

function handlePickAssetEvent(e: Event) {
  pickState.value   = (e as CustomEvent<PickAssetDetail>).detail
  pickKeyword.value = ''
  pickResults.value = []
  // 打开时先拉最新列表(空关键词 = 最近创建)
  void (async () => {
    const libId = libraryStore.currentLibraryId
    if (!libId) return
    pickLoading.value = true
    try {
      const res = await listAssets({ libraryId: libId, page: 1, size: 20, sort: 'createdAt:desc' })
      pickResults.value = res.data.data?.items ?? []
    } finally {
      pickLoading.value = false
    }
  })()
}

onMounted(() => {
  window.addEventListener('spike:replace-asset-ref', handleReplaceEvent)
  window.addEventListener('reels:pick-asset-ref', handlePickAssetEvent)
})

onBeforeUnmount(() => {
  window.removeEventListener('spike:replace-asset-ref', handleReplaceEvent)
  window.removeEventListener('reels:pick-asset-ref', handlePickAssetEvent)
})
</script>

<template>
  <div class="sep">

    <!-- ═══ 全屏加载 ═══ -->
    <div v-if="isLoading" class="sep-center-msg">
      <span class="sep-spinner" />
      <span>加载脚本...</span>
    </div>

    <!-- ═══ 全屏错误 ═══ -->
    <div v-else-if="isError" class="sep-center-msg sep-center-msg--error">
      <AlertCircle :size="32" :stroke-width="1.5" />
      <p>加载失败：{{ (loadError as Error)?.message || '未知错误' }}</p>
      <button class="btn-secondary" @click="refetch()">重试</button>
    </div>

    <!-- ═══ 正常页面 ═══ -->
    <template v-else-if="scriptData">

      <!-- ─── Top bar ─── -->
      <header class="sep-topbar">
        <!-- 返回 -->
        <button class="sep-back" @click="goBack">
          <ArrowLeft :size="15" :stroke-width="1.5" />
          <span>脚本库</span>
        </button>

        <!-- 标题 + 状态 badge -->
        <div class="sep-title-area">
          <input
            v-if="editingTitle"
            ref="titleInputEl"
            v-model="titleInput"
            class="sep-title-input"
            maxlength="500"
            @blur="commitTitle"
            @keydown.enter="commitTitle"
            @keydown.escape="editingTitle = false"
          />
          <h1
            v-else
            class="sep-title"
            :class="{ 'sep-title--editable': isDraftEditable }"
            :title="isDraftEditable ? '点击编辑标题' : ''"
            @click="startEditTitle"
          >
            {{ titleInput || scriptData.title }}
          </h1>

          <span class="badge" :class="statusBadgeClass">
            {{ STATUS_LABELS[scriptData.status] }}
          </span>
        </div>

        <!-- 右侧操作区 -->
        <div class="sep-actions">
          <!-- 保存状态指示(简化版:只用一个 dot + 文字) -->
          <div class="sep-save" :class="`sep-save--${saveStatus}`">
            <Clock v-if="saveStatus === 'saving'" :size="12" :stroke-width="1.5" class="sep-save-icon sep-save-icon--spin" />
            <CheckCircle2 v-else-if="saveStatus === 'saved'" :size="12" :stroke-width="1.5" class="sep-save-icon sep-save-icon--green" />
            <AlertCircle  v-else-if="saveStatus === 'error'" :size="12" :stroke-width="1.5" class="sep-save-icon sep-save-icon--red" />
            <span v-if="saveStatusText" class="sep-save-text">{{ saveStatusText }}</span>
          </div>

          <!-- 新增分镜(ghost icon btn) -->
          <button
            v-if="isDraftEditable"
            class="sep-icon-btn"
            title="新增分镜"
            @click="insertShot"
          >
            <Plus :size="14" :stroke-width="1.5" />
          </button>

          <!-- 版本历史(ghost icon btn) -->
          <button class="sep-icon-btn" title="版本历史" @click="showVersionHistory = true">
            <History :size="14" :stroke-width="1.5" />
          </button>

          <div class="sep-divider" />

          <!-- 提交审核(唯一主色按钮) -->
          <button
            v-if="isDraftEditable"
            class="sep-submit-btn"
            @click="openSubmitReview"
          >
            <Send :size="13" :stroke-width="1.5" />
            <span>提交审核</span>
          </button>
        </div>
      </header>

      <!-- 只读 banner -->
      <div v-if="!isDraftEditable" class="sep-readonly-banner">
        <AlertCircle :size="13" :stroke-width="1.5" />
        当前状态「{{ STATUS_LABELS[scriptData.status] }}」— 脚本已锁定为只读，如需修改请等待审核结论。
      </div>

      <!-- ─── 三栏主体 ─── -->
      <div class="sep-body">
        <!-- 左:Storyboard Rail -->
        <StoryboardRail :items="outlineItems" @pick="scrollToShot" />

        <!-- 中:编辑器 -->
        <main class="sep-main">
          <ScriptEditorCore
            ref="editorRef"
            :initial-content="initialTiptapDoc"
            :readonly="!isDraftEditable"
            :script-id="scriptId"
            @update="handleEditorUpdate"
            @outline-change="handleOutlineChange"
            @word-count-change="(n) => liveWordCount = n"
          />
        </main>

        <!-- 右:ContextDrawer (默认折叠到 48px) -->
        <ContextDrawer
          :shot-count="outlineItems.length"
          :word-count="scriptData.wordCount"
          @insert-asset="onContextInsertAsset"
        />
      </div>

      <!-- ─── 底部状态条 ─── -->
      <BottomStatusBar
        :items="outlineItems"
        :saved-word-count="liveWordCount || scriptData.wordCount"
        :target-duration="null"
        :save-status-text="saveStatusText"
      />

    </template>

    <!-- ═══ 手动保存 Dialog ═══ -->
    <AppDialog v-model:open="showSaveDialog" title="保存版本快照" size="sm">
      <div class="sep-form">
        <label class="sep-label">版本号（可选）</label>
        <AppInput
          v-model="manualVersion"
          placeholder="例：v2.0"
          @keydown.enter="confirmManualSave"
        />
        <p class="sep-help">不填版本号则仅更新内容，不创建可追溯的历史快照。</p>
      </div>
      <template #footer>
        <button class="btn-secondary" @click="showSaveDialog = false">取消</button>
        <button class="btn-primary" @click="confirmManualSave">保存</button>
      </template>
    </AppDialog>

    <!-- ═══ 提交审核 Dialog(M2-010 · 含紧急度 + 审核人 + 附言) ═══ -->
    <SubmitReviewDialog
      v-model:open="showSubmitDialog"
      target-type="script"
      :target-id="scriptId"
      :target-name="titleInput || scriptData?.title || ''"
      :creator-id="scriptData?.createdBy?.id ?? null"
      @success="onSubmitReviewSuccess"
    />

    <!-- ═══ 版本历史 Dialog (M2-005 · 两栏:列表 + 预览) ═══ -->
    <AppDialog v-model:open="showVersionHistory" title="版本历史" size="lg">
      <div class="sep-vh-panel">
        <!-- 左栏 · 版本列表 -->
        <div class="sep-vh-list">
          <div v-if="versionsLoading" class="sep-versions-msg">加载中…</div>
          <template v-else-if="versionsData && versionsData.length > 0">
            <button
              v-for="ver in versionsData"
              :key="ver.id"
              type="button"
              class="sep-version-item"
              :class="{ 'sep-version-item--active': selectedVersionId === ver.id }"
              @click="selectedVersionId = ver.id"
            >
              <div class="sep-version-row">
                <span class="sep-version-name">{{ ver.version }}</span>
                <span
                  class="sep-version-badge"
                  :class="ver.source === 'submit' ? 'sep-version-badge--submit' : ''"
                >
                  {{ ver.source === 'submit' ? '提交' : '手动' }}
                </span>
              </div>
              <div class="sep-version-meta">
                <span>{{ dayjs(ver.createdAt).format('MM-DD HH:mm') }}</span>
                <span>{{ ver.shotCount }}镜</span>
              </div>
            </button>
          </template>
          <div v-else class="sep-versions-msg">暂无快照<br/>⌘S 保存首个版本</div>
        </div>

        <!-- 右栏 · 版本预览 -->
        <div class="sep-vh-preview">
          <!-- 未选中 -->
          <div v-if="!selectedVersionId" class="sep-vh-empty">
            <Eye :size="28" :stroke-width="1.5" />
            <span>选择左侧版本预览</span>
          </div>

          <!-- 加载中 -->
          <div v-else-if="versionDetailLoading" class="sep-vh-empty">
            <span class="sep-vh-loading">加载中…</span>
          </div>

          <!-- 版本详情 -->
          <template v-else-if="versionDetail">
            <div class="sep-vh-preview-head">
              <div class="sep-vh-preview-meta">
                <span class="sep-version-name">{{ versionDetail.version }}</span>
                <span class="sep-version-badge" :class="versionDetail.source === 'submit' ? 'sep-version-badge--submit' : ''">
                  {{ versionDetail.source === 'submit' ? '提交审核' : '手动保存' }}
                </span>
              </div>
              <div class="sep-vh-preview-stats">
                <span>{{ versionDetail.createdBy.name }}</span>
                <span>{{ dayjs(versionDetail.createdAt).format('MM-DD HH:mm') }}</span>
                <span>{{ versionDetail.shotCount }} 镜 · {{ versionDetail.wordCount }} 字</span>
              </div>
            </div>

            <!-- Shot 列表 · 只读预览 -->
            <div class="sep-vh-shots">
              <div
                v-for="(shot, i) in versionDetail.shots"
                :key="i"
                class="sep-vh-shot"
              >
                <div class="sep-vh-shot-header">
                  <span class="sep-vh-shot-index">#{{ shot.index ?? i + 1 }}</span>
                  <span v-if="shot.params?.scene" class="sep-vh-shot-tag">{{ shot.params.scene }}</span>
                  <span v-if="shot.params?.duration" class="sep-vh-shot-duration">{{ shot.params.duration }}s</span>
                </div>
                <p v-if="shot.voiceover" class="sep-vh-shot-text">{{ shot.voiceover }}</p>
                <p v-if="shot.visual" class="sep-vh-shot-desc">{{ shot.visual }}</p>
              </div>
              <div v-if="!versionDetail.shots?.length" class="sep-versions-msg">此版本无分镜内容</div>
            </div>
          </template>
        </div>
      </div>

      <template #footer>
        <button class="btn-secondary" @click="showVersionHistory = false">关闭</button>
        <button
          v-if="versionDetail && isDraftEditable"
          class="btn-primary"
          :disabled="restoring"
          @click="restoreVersion"
        >
          <RotateCcw :size="14" :stroke-width="1.5" />
          {{ restoring ? '恢复中…' : '恢复到此版本' }}
        </button>
      </template>
    </AppDialog>

    <!-- ═══ 更换素材 Dialog ═══ -->
    <AppDialog
      :open="replaceState !== null"
      title="更换素材"
      size="sm"
      @update:open="(v) => { if (!v) { replaceState = null; replaceKeyword = ''; replaceResults = [] } }"
    >
      <div class="sep-replace">
        <AppInput
          v-model="replaceKeyword"
          placeholder="搜索素材关键词…"
          autofocus
        />
        <div v-if="replaceLoading" class="sep-replace-state">
          <Loader2 :size="16" :stroke-width="1.5" class="sep-replace-spin" />
        </div>
        <ul v-else-if="replaceResults.length > 0" class="sep-replace-list">
          <li
            v-for="asset in replaceResults"
            :key="asset.id"
            class="sep-replace-item"
            @click="onPickReplacement(asset)"
          >
            <div class="sep-replace-thumb">
              <img
                v-if="asset.thumbnailUrl"
                :src="asset.thumbnailUrl"
                :alt="asset.title"
                class="sep-replace-thumb-img"
                draggable="false"
              />
              <Film v-else :size="13" :stroke-width="1.5" />
            </div>
            <div class="sep-replace-info">
              <div class="sep-replace-title">{{ asset.title }}</div>
              <div v-if="asset.format" class="sep-replace-meta">{{ asset.format.toUpperCase() }}</div>
            </div>
          </li>
        </ul>
        <p v-else-if="replaceKeyword && !replaceLoading" class="sep-replace-empty">未找到相关素材</p>
        <p v-else class="sep-replace-empty">输入关键词搜索可替换的素材</p>
      </div>
    </AppDialog>

    <!-- ═══ 关联素材 Dialog(从 shotCard 头部「🔗」按钮触发)═══ -->
    <AppDialog
      :open="pickState !== null"
      title="关联素材"
      size="sm"
      @update:open="(v) => { if (!v) { pickState = null; pickKeyword = ''; pickResults = [] } }"
    >
      <div class="sep-replace">
        <AppInput
          v-model="pickKeyword"
          placeholder="搜索素材(空则展示最近上传)…"
          autofocus
        />
        <div v-if="pickLoading" class="sep-replace-state">
          <Loader2 :size="16" :stroke-width="1.5" class="sep-replace-spin" />
        </div>
        <ul v-else-if="pickResults.length > 0" class="sep-replace-list">
          <li
            v-for="asset in pickResults"
            :key="asset.id"
            class="sep-replace-item"
            @click="onPickAssetForShot(asset)"
          >
            <div class="sep-replace-thumb">
              <img
                v-if="asset.thumbnailUrl"
                :src="asset.thumbnailUrl"
                :alt="asset.title"
                class="sep-replace-thumb-img"
                draggable="false"
              />
              <Film v-else :size="13" :stroke-width="1.5" />
            </div>
            <div class="sep-replace-info">
              <div class="sep-replace-title">{{ asset.title }}</div>
              <div v-if="asset.format" class="sep-replace-meta">{{ asset.format.toUpperCase() }}</div>
            </div>
          </li>
        </ul>
        <p v-else class="sep-replace-empty">当前工作区还没有素材,先去素材库上传</p>
      </div>
    </AppDialog>

  </div>
</template>

<style scoped>
/* ═════════════════════════════════════════════
   Page shell
════════════════════════════════════════════ */
.sep {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--c-bg);
  overflow: hidden;
}

/* ─── Loading / Error ─── */
.sep-center-msg {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-3);
  color: var(--c-text-2);
  font-size: var(--fs-14);
}

.sep-center-msg--error { color: var(--c-danger); }

.sep-spinner {
  width: 24px;
  height: 24px;
  border: 2px solid var(--c-border);
  border-top-color: var(--c-primary);
  border-radius: 50%;
  animation: sep-spin 0.8s linear infinite;
}

@keyframes sep-spin { to { transform: rotate(360deg); } }

/* ═════════════════════════════════════════════
   Top bar
════════════════════════════════════════════ */
.sep-topbar {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  height: 44px;
  padding: 0 var(--s-4);
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
  flex-shrink: 0;
}

.sep-back {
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

.sep-back:hover { background: var(--c-overlay-soft); color: var(--c-text); }

/* Title area */
.sep-title-area {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  flex: 1;
  min-width: 0;
}

.sep-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 320px;
}

.sep-title--editable {
  cursor: text;
  padding: 2px var(--s-1);
  border-radius: var(--r-sm);
  transition: background var(--dur-fast);
}

.sep-title--editable:hover { background: var(--c-overlay-soft); }

.sep-title-input {
  font-size: var(--fs-15);
  font-weight: 600;
  border: 1px solid var(--c-primary);
  border-radius: var(--r-sm);
  padding: 2px var(--s-2);
  box-shadow: var(--sh-focus);
  outline: none;
  color: var(--c-text);
  background: var(--c-surface);
  max-width: 320px;
  min-width: 100px;
}

/* Badge(复用 ScriptPage 样式) */
.badge {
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
.badge-warning { background: var(--c-warning-bg); color: var(--c-warning); }
.badge-info    { background: rgba(90, 200, 250, 0.10); color: var(--c-info); }
.badge-success { background: var(--c-success-bg); color: var(--c-success); }
.badge-danger  { background: var(--c-danger-bg); color: var(--c-danger); }

/* Actions */
.sep-actions {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  flex-shrink: 0;
}

.sep-save {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-12);
  color: var(--c-text-3);
  min-width: 90px;
}

.sep-save-icon--spin { animation: sep-spin 1s linear infinite; }
.sep-save--saved  .sep-save-icon--green { color: var(--c-success); }
.sep-save--error  .sep-save-icon--red   { color: var(--c-danger); }
.sep-save--error  .sep-save-text        { color: var(--c-danger); }

/* Ghost icon button (顶栏 +/历史) · 只在 hover 时显现边框,平时纯图标 */
.sep-icon-btn {
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: var(--c-text-2);
  border-radius: var(--r-md);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.sep-icon-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

/* 垂直细分隔 · 主色按钮前的呼吸 */
.sep-divider {
  width: 1px;
  height: 18px;
  background: var(--c-border);
  margin: 0 2px;
  flex-shrink: 0;
}

.sep-submit-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-3);
  border: none;
  border-radius: var(--r-md);
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-13);
  font-weight: 600;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.sep-submit-btn:hover:not(:disabled) { background: var(--c-primary-hover); }
.sep-submit-btn:disabled { opacity: 0.6; cursor: not-allowed; }

/* ═════════════════════════════════════════════
   Readonly banner
════════════════════════════════════════════ */
.sep-readonly-banner {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-4);
  background: var(--c-warning-bg);
  color: var(--c-warning);
  font-size: var(--fs-13);
  border-bottom: 1px solid rgba(232, 146, 0, 0.2);
  flex-shrink: 0;
}

/* ═════════════════════════════════════════════
   Three-column body
════════════════════════════════════════════ */
.sep-body {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

/* ─── Center: Editor ─── */
.sep-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

/* ═════════════════════════════════════════════
   Dialog 内容
════════════════════════════════════════════ */
.sep-form {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.sep-label {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text-2);
}

.sep-help {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin: 0;
}

.sep-confirm-text {
  font-size: var(--fs-14);
  color: var(--c-text);
  margin: 0;
  line-height: 1.6;
}

/* ══ 版本历史 · M2-005 两栏面板 ══ */
.sep-vh-panel {
  display: flex;
  gap: var(--s-3);
  height: 420px;
  min-height: 0;
}

/* 左栏:版本列表 */
.sep-vh-list {
  width: 180px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  overflow-y: auto;
  border-right: 1px solid var(--c-border);
  padding-right: var(--s-3);
}

/* 右栏:预览区 */
.sep-vh-preview {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.sep-versions-msg {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  text-align: center;
  padding: var(--s-4) var(--s-2);
  line-height: 1.6;
}

.sep-version-item {
  padding: var(--s-2) var(--s-2);
  border: 1px solid transparent;
  border-radius: var(--r-sm);
  background: transparent;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: all var(--dur-fast);
  width: 100%;
}

.sep-version-item:hover {
  background: var(--c-overlay-soft);
  border-color: var(--c-border);
}

.sep-version-item--active {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
}

.sep-version-row {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  margin-bottom: 2px;
}

.sep-version-name {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text);
  font-variant-numeric: tabular-nums;
}

.sep-version-badge {
  font-size: var(--fs-10);
  padding: 1px var(--s-1);
  border-radius: 999px;
  background: var(--c-overlay-medium);
  color: var(--c-text-2);
  white-space: nowrap;
}

.sep-version-badge--submit {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.sep-version-meta {
  display: flex;
  gap: var(--s-2);
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

/* 右栏:空态 */
.sep-vh-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.sep-vh-loading {
  font-size: var(--fs-13);
  color: var(--c-text-3);
}

/* 右栏:版本元数据 header */
.sep-vh-preview-head {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding-bottom: var(--s-3);
  border-bottom: 1px solid var(--c-border);
}

.sep-vh-preview-meta {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.sep-vh-preview-stats {
  display: flex;
  gap: var(--s-3);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

/* 右栏:Shot 卡片列表 */
.sep-vh-shots {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.sep-vh-shot {
  padding: var(--s-2) var(--s-3);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
}

.sep-vh-shot-header {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  margin-bottom: var(--s-1);
}

.sep-vh-shot-index {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.sep-vh-shot-tag {
  font-size: var(--fs-11);
  padding: 1px var(--s-2);
  background: var(--c-overlay-soft);
  color: var(--c-text-2);
  border-radius: var(--r-sm);
}

.sep-vh-shot-duration {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-left: auto;
  font-variant-numeric: tabular-nums;
}

.sep-vh-shot-text {
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.55;
  margin: 0 0 var(--s-1);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.sep-vh-shot-desc {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.5;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ═════════════════════════════════════════════
   Shared button classes
════════════════════════════════════════════ */
.btn-primary {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-4);
  border: none;
  border-radius: var(--r-md);
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-14);
  font-weight: 600;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.btn-primary:hover:not(:disabled) { background: var(--c-primary-hover); }
.btn-primary:disabled { opacity: 0.6; cursor: not-allowed; }

.btn-secondary {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-4);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface);
  color: var(--c-text-2);
  font-size: var(--fs-14);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.btn-secondary:hover { background: var(--c-overlay-soft); }

/* ===== 更换素材 Dialog ===== */
.sep-replace {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  min-width: 300px; /* design-system: no token for 300px */
}

.sep-replace-state {
  display: flex;
  justify-content: center;
  padding: var(--s-4);
  color: var(--c-text-3);
}

.sep-replace-spin {
  animation: sep-spin 0.8s linear infinite;
}

@keyframes sep-spin {
  to { transform: rotate(360deg); }
}

.sep-replace-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 2px; /* design-system: no token for 2px */
  max-height: 300px; /* design-system: no token for 300px */
  overflow-y: auto;
}

.sep-replace-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  border: 1px solid transparent;
  transition: all var(--dur-fast);
}

.sep-replace-item:hover {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
}

.sep-replace-thumb { /* design-system: no token for thumbnail dimensions */
  width: 44px;
  height: 28px;
  border-radius: var(--r-sm);
  overflow: hidden;
  background: var(--c-surface-2);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  color: var(--c-text-3);
}

.sep-replace-thumb-img { width: 100%; height: 100%; object-fit: cover; }

.sep-replace-info { flex: 1; min-width: 0; }

.sep-replace-title {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sep-replace-meta {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-primary);
}

.sep-replace-empty {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  text-align: center;
  padding: var(--s-3);
  margin: 0;
}
</style>
