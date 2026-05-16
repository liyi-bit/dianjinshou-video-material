<script setup lang="ts">
/**
 * AI 生成脚本草稿 Dialog · 三模式自适应版
 *
 * 三种显示模式（由内部状态驱动）：
 *   asset       — 有素材预填或从选择器选中后，展示封面预览 + 上下文芯片
 *   picker      — 从脚本页进入且选中"引用素材"Tab 时，展示库/文件夹/素材三级选择器
 *   description — 选中"自由描述"Tab 时，展示描述文本框
 *
 * 契约：POST /v1/scripts/from-ai-parse/enqueue（异步入队）
 */
import { computed, ref, watch } from 'vue'
import {
  Sparkles as IconSparkles,
  Check as IconCheck,
  X as IconX,
  Mic as IconMic,
  Flame as IconFlame,
  Eye as IconEye,
  Loader2 as IconLoader,
  Film as IconFilm,
} from 'lucide-vue-next'
import AppDialog from '@/components/primitives/AppDialog.vue'
import AppInput from '@/components/primitives/AppInput.vue'
import AppSelect from '@/components/primitives/AppSelect.vue'
import { enqueueScriptGen, scriptGenPreflight, type ScriptGenPreflight } from '@/api/script'
import type { BackendError } from '@/api/http'
import { listLibraries } from '@/api/library'
import { getFolderTree } from '@/api/folder'
import { listAssets } from '@/api/asset'
import type { LibraryDTO, FolderTreeNodeDTO } from '@/types/library'
import type { AssetListItemDTO } from '@/types/asset'
import { useTaskCenterStore } from '@/stores/taskCenter'
import { formatDuration } from '@/utils/format'

const props = defineProps<{
  open: boolean
  prefillAssetIds?: string[]
  assetTitle?: string
  assetThumbnailUrl?: string      // 素材封面 URL（从素材库进入时传入）
}>()
const emit = defineEmits<{ 'update:open': [v: boolean] }>()

const taskCenter = useTaskCenterStore()

// ── Tab 状态 ──
type DialogTab = 'asset-ref' | 'description'
const activeTab = ref<DialogTab>('asset-ref')

// ── 素材预览状态（asset tab + 已选中素材） ──
const assetId = ref<number | null>(null)
const assetPreview = ref<{
  thumbnailUrl: string | null
  title: string
  duration: number | null
} | null>(null)
const preflight = ref<ScriptGenPreflight | null>(null)
const preflightLoading = ref(false)

// ── 选择器状态（asset tab + 未选素材时展示） ──
const pickerLibraries = ref<LibraryDTO[]>([])
const pickerSelectedLibraryId = ref<number | null>(null)
const pickerFolders = ref<FolderTreeNodeDTO[]>([])
const pickerSelectedFolderId = ref<number | null>(null)
const pickerAssets = ref<AssetListItemDTO[]>([])
const pickerLoading = ref(false)

// ── 描述状态 ──
const descriptionText = ref('')

// ── 共用表单 ──
const scriptName = ref('')
const shotCount = ref<number>(8)
const enqueuing = ref(false)
const errorMsg = ref('')

const SHOT_COUNT_OPTIONS = [
  { label: '4 个镜头（约 30 秒）', value: 4 },
  { label: '6 个镜头（约 45 秒）', value: 6 },
  { label: '8 个镜头（约 60 秒）', value: 8 },
  { label: '10 个镜头（约 90 秒）', value: 10 },
  { label: '12 个镜头（约 2 分钟）', value: 12 },
  { label: '15 个镜头（约 3 分钟）', value: 15 },
]

function shotCountToSeconds(n: number): number { return n * 8 }

// ── 计算属性 ──
const hasPrefill = computed(() => !!props.prefillAssetIds?.length)
const showModeToggle = computed(() => !hasPrefill.value)
const showPicker = computed(() => activeTab.value === 'asset-ref' && assetId.value == null)
const showAssetPreview = computed(() => activeTab.value === 'asset-ref' && assetId.value != null)
const dialogSize = computed(() => showPicker.value ? 'lg' : 'md')

const hasAnyContext = computed(() => {
  const p = preflight.value
  return !!(p && (p.hasSrt || p.hasVision || p.hasHotspots))
})

const canSubmit = computed(() => {
  if (enqueuing.value) return false
  if (activeTab.value === 'asset-ref') return assetId.value != null && hasAnyContext.value
  return descriptionText.value.trim().length > 0
})

// ── Dialog 开关监听 ──
watch(() => props.open, (v) => {
  if (v) {
    errorMsg.value = ''
    shotCount.value = 8
    descriptionText.value = ''
    activeTab.value = 'asset-ref'

    const raw = props.prefillAssetIds?.[0]
    const n = raw ? Number(raw) : NaN
    const prefillId = Number.isFinite(n) && n > 0 ? n : null
    assetId.value = prefillId

    if (prefillId != null) {
      assetPreview.value = {
        thumbnailUrl: props.assetThumbnailUrl ?? null,
        title: props.assetTitle ?? `素材 #${prefillId}`,
        duration: null,
      }
      scriptName.value = props.assetTitle
        ? `AI 脚本草稿 · ${props.assetTitle}`
        : `AI 脚本草稿 · 素材 #${prefillId}`
      refreshPreflight()
    } else {
      assetPreview.value = null
      preflight.value = null
      scriptName.value = ''
      loadLibraries()
    }
  } else {
    assetId.value = null
    assetPreview.value = null
    preflight.value = null
    pickerAssets.value = []
    pickerFolders.value = []
    pickerLibraries.value = []
    pickerSelectedLibraryId.value = null
    pickerSelectedFolderId.value = null
  }
})

// 选中 library 时加载 folder 树 + 素材
watch(pickerSelectedLibraryId, (id) => {
  if (id == null) return
  pickerSelectedFolderId.value = null
  loadFolders(id)
  loadPickerAssets()
})

// 切换 folder 时重新加载素材
watch(pickerSelectedFolderId, () => { loadPickerAssets() })

// ── 数据加载 ──
async function loadLibraries() {
  try {
    const res = await listLibraries()
    pickerLibraries.value = res.data.data ?? []
    if (pickerLibraries.value.length > 0 && pickerSelectedLibraryId.value == null) {
      pickerSelectedLibraryId.value = pickerLibraries.value[0].id
    }
  } catch {
    pickerLibraries.value = []
  }
}

async function loadFolders(libraryId: number) {
  try {
    const res = await getFolderTree(libraryId)
    pickerFolders.value = res.data.data ?? []
  } catch {
    pickerFolders.value = []
  }
}

async function loadPickerAssets() {
  const libId = pickerSelectedLibraryId.value
  if (libId == null) return
  pickerLoading.value = true
  try {
    const res = await listAssets({
      libraryId: libId,
      folderId: pickerSelectedFolderId.value ?? undefined,
      page: 1,
      size: 12,
    })
    pickerAssets.value = res.data.data?.items ?? []
  } catch {
    pickerAssets.value = []
  } finally {
    pickerLoading.value = false
  }
}

async function refreshPreflight() {
  const id = assetId.value
  if (id == null) { preflight.value = null; return }
  preflightLoading.value = true
  try {
    const res = await scriptGenPreflight(id)
    preflight.value = res.data.data
  } catch {
    preflight.value = { hasSrt: false, hasVision: false, hasHotspots: false }
  } finally {
    preflightLoading.value = false
  }
}

// ── 选择器：选中某素材 ──
function selectPickerAsset(asset: AssetListItemDTO) {
  assetId.value = asset.id
  assetPreview.value = {
    thumbnailUrl: asset.thumbnailUrl ?? null,
    title: asset.title,
    duration: asset.duration ?? null,
  }
  scriptName.value = `AI 脚本草稿 · ${asset.title}`
  refreshPreflight()
}

// ── 取消选中素材（回到 picker） ──
function clearSelectedAsset() {
  assetId.value = null
  assetPreview.value = null
  preflight.value = null
  scriptName.value = ''
}

// ── Tab 切换 ──
function switchToAssetRef() {
  activeTab.value = 'asset-ref'
  if (assetId.value == null && pickerLibraries.value.length === 0) {
    loadLibraries()
  }
}

function switchToDescription() {
  activeTab.value = 'description'
}

// ── 提交 ──
async function onSubmit() {
  if (!canSubmit.value) return
  errorMsg.value = ''
  enqueuing.value = true
  try {
    if (activeTab.value === 'asset-ref') {
      if (assetId.value == null) return
      await enqueueScriptGen({
        assetId: assetId.value,
        scriptName: scriptName.value.trim() || undefined,
        targetDuration: shotCountToSeconds(shotCount.value),
      })
    } else {
      await enqueueScriptGen({
        scriptName: scriptName.value.trim() || undefined,
        targetDuration: shotCountToSeconds(shotCount.value),
        prompt: descriptionText.value.trim(),
      })
    }
    emit('update:open', false)
    taskCenter.open('script-gen')
  } catch (e: unknown) {
    const err = e as BackendError
    if (err.code === 422001) {
      errorMsg.value = '当前素材缺少 AI 解析数据，请先完成 AI 解析后再生成脚本'
    } else {
      errorMsg.value = err.message || '提交失败，请重试'
    }
  } finally {
    enqueuing.value = false
  }
}

function closeDialog() {
  if (enqueuing.value) return
  emit('update:open', false)
}
</script>

<template>
  <AppDialog
    :open="props.open"
    title="AI 生成脚本草稿"
    :size="dialogSize"
    :closable="!enqueuing"
    @update:open="(v) => { if (!v) closeDialog() }"
  >
    <div class="agd-wrap" :class="{ 'agd-wrap-lg': showPicker }">
      <!-- Hero Banner -->
      <div class="agd-hero">
        <div class="agd-hero-icon">
          <IconSparkles :size="20" :stroke-width="1.5" />
        </div>
        <div class="agd-hero-text">
          基于素材 AI 解析结果，或根据描述，自动生成分镜稿。生成任务在后台运行，完成后通知你。
        </div>
      </div>

      <!-- Mode Toggle（仅从脚本页进入时显示） -->
      <div v-if="showModeToggle" class="agd-tabs">
        <button
          type="button"
          class="agd-tab"
          :class="{ 'is-active': activeTab === 'asset-ref' }"
          @click="switchToAssetRef"
        >
          引用素材
        </button>
        <button
          type="button"
          class="agd-tab"
          :class="{ 'is-active': activeTab === 'description' }"
          @click="switchToDescription"
        >
          自由描述
        </button>
      </div>

      <!-- ════ asset-ref Tab ════ -->
      <template v-if="activeTab === 'asset-ref'">

        <!-- 素材预览条（已选中素材后显示） -->
        <div v-if="showAssetPreview" class="agd-asset-preview">
          <div class="agd-asset-thumb">
            <img
              v-if="assetPreview?.thumbnailUrl"
              :src="assetPreview.thumbnailUrl"
              :alt="assetPreview?.title"
              class="agd-asset-thumb-img"
            />
            <div v-else class="agd-asset-thumb-empty">
              <IconFilm :size="18" :stroke-width="1.25" />
            </div>
          </div>
          <div class="agd-asset-info">
            <div class="agd-asset-name">{{ assetPreview?.title }}</div>
            <div v-if="assetPreview?.duration" class="agd-asset-dur">
              {{ formatDuration(assetPreview.duration) }}
            </div>
          </div>
          <!-- 从脚本页进入时可以取消选中，回到 picker -->
          <button
            v-if="showModeToggle"
            type="button"
            class="agd-asset-clear"
            title="重新选择"
            @click="clearSelectedAsset"
          >
            <IconX :size="14" :stroke-width="2" />
          </button>
        </div>

        <!-- 可用上下文芯片（已选素材时显示） -->
        <div v-if="showAssetPreview" class="agd-ctx">
          <div class="agd-ctx-label">
            可用上下文
            <IconLoader v-if="preflightLoading" :size="12" :stroke-width="1.5" class="agd-spin" />
          </div>
          <div class="agd-chips">
            <span class="agd-chip" :class="{ 'is-on': preflight?.hasSrt, 'is-off': preflight && !preflight.hasSrt }">
              <IconMic :size="12" :stroke-width="1.75" />
              口播稿
              <IconCheck v-if="preflight?.hasSrt" :size="10" :stroke-width="2.5" />
              <IconX v-else-if="preflight && !preflight.hasSrt" :size="10" :stroke-width="2.5" />
            </span>
            <span class="agd-chip" :class="{ 'is-on': preflight?.hasVision, 'is-off': preflight && !preflight.hasVision }">
              <IconEye :size="12" :stroke-width="1.75" />
              视觉解析
              <IconCheck v-if="preflight?.hasVision" :size="10" :stroke-width="2.5" />
              <IconX v-else-if="preflight && !preflight.hasVision" :size="10" :stroke-width="2.5" />
            </span>
            <span class="agd-chip" :class="{ 'is-on': preflight?.hasHotspots, 'is-off': preflight && !preflight.hasHotspots }">
              <IconFlame :size="12" :stroke-width="1.75" />
              爆点标注
              <IconCheck v-if="preflight?.hasHotspots" :size="10" :stroke-width="2.5" />
              <IconX v-else-if="preflight && !preflight.hasHotspots" :size="10" :stroke-width="2.5" />
            </span>
          </div>
          <div v-if="preflight && !hasAnyContext" class="agd-no-ctx">
            该素材暂无 AI 数据，请先完成 AI 解析或口播稿提取
          </div>
        </div>

        <!-- ── 素材选择器（未选素材时展示） ── -->
        <div v-if="showPicker" class="agd-picker">
          <!-- Library 下拉 -->
          <div class="agd-picker-header">
            <select
              v-model="pickerSelectedLibraryId"
              class="agd-picker-lib-select"
            >
              <option v-for="lib in pickerLibraries" :key="lib.id" :value="lib.id">
                {{ lib.name }}
              </option>
            </select>
          </div>

          <!-- Folder Chips -->
          <div v-if="pickerFolders.length > 0" class="agd-picker-folders">
            <button
              type="button"
              class="agd-folder-chip"
              :class="{ 'is-active': pickerSelectedFolderId == null }"
              @click="pickerSelectedFolderId = null"
            >
              全部
            </button>
            <button
              v-for="folder in pickerFolders"
              :key="folder.id"
              type="button"
              class="agd-folder-chip"
              :class="{ 'is-active': pickerSelectedFolderId === folder.id }"
              @click="pickerSelectedFolderId = folder.id"
            >
              {{ folder.name }}
            </button>
          </div>

          <!-- Asset Grid -->
          <div class="agd-picker-assets">
            <div v-if="pickerLoading" class="agd-picker-loading">
              <IconLoader :size="20" :stroke-width="1.5" class="agd-spin" />
            </div>
            <div v-else-if="pickerAssets.length === 0" class="agd-picker-empty">
              暂无素材
            </div>
            <div v-else class="agd-picker-grid">
              <button
                v-for="asset in pickerAssets"
                :key="asset.id"
                type="button"
                class="agd-picker-card"
                @click="selectPickerAsset(asset)"
              >
                <div class="agd-picker-card-thumb">
                  <img
                    v-if="asset.thumbnailUrl"
                    :src="asset.thumbnailUrl"
                    :alt="asset.title"
                    loading="lazy"
                    class="agd-picker-card-img"
                  />
                  <div v-else class="agd-picker-card-empty">
                    <IconFilm :size="20" :stroke-width="1.25" />
                  </div>
                  <span v-if="asset.duration" class="agd-picker-card-dur">
                    {{ formatDuration(asset.duration) }}
                  </span>
                </div>
                <div class="agd-picker-card-name">{{ asset.title }}</div>
              </button>
            </div>
          </div>
        </div>
      </template>

      <!-- ════ description Tab ════ -->
      <template v-if="activeTab === 'description'">
        <div class="agd-field">
          <label class="agd-label">脚本描述</label>
          <textarea
            v-model="descriptionText"
            class="agd-textarea"
            placeholder="描述脚本主题、风格、目标受众、核心卖点…（最多 2000 字）"
            maxlength="2000"
            rows="5"
          />
          <div class="agd-textarea-count">{{ descriptionText.length }}/2000</div>
        </div>
      </template>

      <!-- ════ 共用配置字段（picker 模式下不显示） ════ -->
      <template v-if="!showPicker">
        <div class="agd-field">
          <label class="agd-label">脚本名称</label>
          <AppInput v-model="scriptName" placeholder="AI 脚本草稿…" size="sm" />
        </div>

        <div class="agd-field">
          <label class="agd-label">镜头数量</label>
          <AppSelect v-model="shotCount" :options="SHOT_COUNT_OPTIONS" size="sm" />
        </div>
      </template>

      <div v-if="errorMsg" class="agd-error">{{ errorMsg }}</div>
    </div>

    <template #footer>
      <button type="button" class="btn-secondary" :disabled="enqueuing" @click="closeDialog">
        取消
      </button>
      <button
        v-if="!showPicker"
        type="button"
        class="btn-primary"
        :disabled="!canSubmit"
        @click="onSubmit"
      >
        <IconSparkles :size="13" :stroke-width="1.5" />
        {{ enqueuing ? '提交中…' : '开始生成' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.agd-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

/* ── Hero Banner ── */
.agd-hero {
  --agd-hero-fg: #fff;
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
  padding: var(--s-3) var(--s-4);
  background: linear-gradient(135deg, var(--c-primary) 0%, var(--c-purple) 100%);
  border-radius: var(--r-md);
  margin: calc(var(--s-1) * -1) 0 0;
}

.agd-hero-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: var(--r-sm);
  background: rgba(255, 255, 255, 0.18);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--agd-hero-fg);
}

.agd-hero-text {
  font-size: var(--fs-12);
  color: color-mix(in srgb, var(--agd-hero-fg) 90%, transparent);
  line-height: 1.55;
  padding-top: calc(var(--s-1) + 2px);
}

/* ── Mode Tabs ── */
.agd-tabs {
  display: flex;
  gap: 2px;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  padding: 2px;
}

.agd-tab {
  flex: 1;
  padding: var(--s-1) var(--s-3);
  border-radius: calc(var(--r-sm) - 2px);
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text-2);
  background: transparent;
  border: none;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.agd-tab.is-active {
  background: var(--c-surface);
  color: var(--c-text);
  box-shadow: var(--sh-1);
}

/* ── 素材预览条 ── */
.agd-asset-preview {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-3);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow: hidden;
}

.agd-asset-thumb {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  border-radius: var(--r-sm);
  overflow: hidden;
  background: var(--c-surface-3);
  display: flex;
  align-items: center;
  justify-content: center;
}

.agd-asset-thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.agd-asset-thumb-empty {
  color: var(--c-text-3);
}

.agd-asset-info {
  flex: 1;
  min-width: 0;
}

.agd-asset-name {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.agd-asset-dur {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-top: 2px;
}

.agd-asset-clear {
  width: 24px;
  height: 24px;
  border-radius: var(--r-sm);
  border: none;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.agd-asset-clear:hover {
  background: var(--c-surface-3);
  color: var(--c-text);
}

/* ── 上下文芯片区 ── */
.agd-ctx {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.agd-ctx-label {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.agd-chips {
  display: flex;
  gap: var(--s-2);
  flex-wrap: wrap;
}

.agd-chip {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  border-radius: 999px;
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-3);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  transition: all var(--dur-fast);
}

.agd-chip.is-on {
  color: var(--c-success);
  border-color: var(--c-success);
  background: color-mix(in srgb, var(--c-success) 8%, transparent);
}

.agd-chip.is-off {
  opacity: 0.65;
}

.agd-no-ctx {
  font-size: var(--fs-12);
  color: var(--c-warning);
  background: color-mix(in srgb, var(--c-warning) 8%, transparent);
  border: 1px solid color-mix(in srgb, var(--c-warning) 30%, transparent);
  border-radius: var(--r-sm);
  padding: var(--s-2) var(--s-3);
}

/* ── 素材选择器 ── */
.agd-picker {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.agd-picker-header {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.agd-picker-lib-select {
  flex: 1;
  height: 32px;
  padding: 0 var(--s-3);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  font-size: var(--fs-13);
  color: var(--c-text);
  cursor: pointer;
}

.agd-picker-folders {
  display: flex;
  gap: var(--s-2);
  flex-wrap: wrap;
}

.agd-folder-chip {
  padding: 3px var(--s-3);
  border-radius: 999px;
  font-size: var(--fs-12);
  border: 1px solid var(--c-border);
  background: var(--c-surface-2);
  color: var(--c-text-2);
  cursor: pointer;
  transition: all var(--dur-fast);
  white-space: nowrap;
}

.agd-folder-chip.is-active {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
  color: var(--c-primary);
}

.agd-picker-assets {
  min-height: 160px;
}

.agd-picker-loading,
.agd-picker-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 160px;
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.agd-picker-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--s-2);
}

.agd-picker-card {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  overflow: hidden;
  cursor: pointer;
  transition: all var(--dur-fast);
  text-align: left;
}

.agd-picker-card:hover {
  border-color: var(--c-primary);
  box-shadow: 0 0 0 2px var(--c-primary-bg);
}

.agd-picker-card-thumb {
  position: relative;
  aspect-ratio: 9/16;
  background: var(--c-surface-3);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.agd-picker-card-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.agd-picker-card-empty {
  color: var(--c-text-3);
}

.agd-picker-card-dur {
  position: absolute;
  bottom: 3px;
  right: 4px;
  font-size: var(--fs-10);
  color: #fff;
  background: rgba(0, 0, 0, 0.55);
  border-radius: 3px;
  padding: 0 3px;
}

.agd-picker-card-name {
  font-size: var(--fs-11);
  color: var(--c-text-2);
  padding: 0 var(--s-2) var(--s-1);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ── 描述文本框 ── */
.agd-textarea {
  width: 100%;
  padding: var(--s-2) var(--s-3);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.6;
  resize: vertical;
  font-family: inherit;
  box-sizing: border-box;
}

.agd-textarea:focus {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: 0 0 0 3px var(--c-primary-bg);
}

.agd-textarea-count {
  text-align: right;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-top: calc(var(--s-1) * -1);
}

/* ── 表单字段 ── */
.agd-field {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}

.agd-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
}

.agd-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  padding: var(--s-2) var(--s-3);
  background: color-mix(in srgb, var(--c-danger) 8%, transparent);
  border-radius: var(--r-sm);
}

/* ── loading 旋转 ── */
.agd-spin {
  animation: agd-spin 0.8s linear infinite;
}
@keyframes agd-spin { to { transform: rotate(360deg); } }
</style>
