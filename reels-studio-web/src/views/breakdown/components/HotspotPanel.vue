<script setup lang="ts">
/**
 * P05 · 爆点列表面板
 *
 * 顶部：✨ AI 爆点分析按钮 + 进度条 + 状态文案
 * 内容态：
 *   - running/pending → 参考 images/znlp.png 的"智能拉片中"大态(图标 + 旋转圈 + 文案)
 *   - failed          → 红色错误态 + 重试按钮
 *   - 正常            → 卡片列表,支持内联编辑 + 评论折叠区
 */
import { computed, reactive, ref } from 'vue'
import {
  Sparkles,
  Loader2,
  Video,
  Pencil,
  Trash2,
  Check,
  X,
  MessageSquare,
  Plus,
  Film,
} from 'lucide-vue-next'
import type { HotspotUpsertRequest, HotspotVo } from '@/api/breakdown'
import HotspotCommentList from './HotspotCommentList.vue'
import AppDialog from '@/components/primitives/AppDialog.vue'

const props = defineProps<{
  hotspots: HotspotVo[]
  isRunning: boolean
  starting: boolean
  progress: number
  progressMessage: string | null
  errorMessage: string | null
  status: string | null
  rangeStartMs: number | null
  rangeEndMs: number | null
  currentUserId: number | null
}>()

const emit = defineEmits<{
  (e: 'start', opts?: { keepExisting?: boolean }): void
  (e: 'seek', ms: number): void
  (e: 'patch', hotspotId: string, req: HotspotUpsertRequest): void
  (e: 'remove', hotspotId: string): void
}>()

const buttonDisabled = computed(() => props.isRunning || props.starting)
const showRunning = computed(() => props.isRunning || props.status === 'pending')
const isEmpty = computed(() => props.hotspots.length === 0 && !showRunning.value)

// 再次解析确认
const reparseOpen = ref(false)
function onAiClick() {
  if (buttonDisabled.value) return
  if (props.hotspots.length > 0) {
    reparseOpen.value = true
  } else {
    emit('start')
  }
}
function closeReparse() {
  reparseOpen.value = false
}
function reparseKeep() {
  reparseOpen.value = false
  emit('start', { keepExisting: true })
}
function reparseReplace() {
  reparseOpen.value = false
  emit('start', { keepExisting: false })
}

function formatTime(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000))
  const m = Math.floor(totalSec / 60)
  const s = totalSec % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

function formatMsInput(ms: number): string {
  return (ms / 1000).toFixed(2)
}
function parseMsInput(text: string): number {
  const n = Number(text)
  if (!Number.isFinite(n) || n < 0) return 0
  return Math.round(n * 1000)
}

const tagColors = ['var(--c-pink)', 'var(--c-purple)', 'var(--c-warning)', 'var(--c-info)', 'var(--c-success)']
function tagColor(idx: number) {
  return tagColors[idx % tagColors.length]
}

// ── 内联编辑状态 ──
type Draft = {
  startMs: number
  endMs: number
  title: string
  productDisplay: string
  keyElements: string
  contentStrategy: string
  productionSkill: string
  hotspotRelation: string
  tags: string[]
  newTag: string
}
const editingId = ref<string | null>(null)
const editError = ref('')
const draft = reactive<Draft>({
  startMs: 0,
  endMs: 0,
  title: '',
  productDisplay: '',
  keyElements: '',
  contentStrategy: '',
  productionSkill: '',
  hotspotRelation: '',
  tags: [],
  newTag: '',
})

function startEdit(hp: HotspotVo) {
  editingId.value = hp.hotspotId
  editError.value = ''
  draft.startMs = hp.startMs
  draft.endMs = hp.endMs
  draft.title = hp.title ?? ''
  draft.productDisplay = hp.productDisplay ?? ''
  draft.keyElements = hp.keyElements ?? ''
  draft.contentStrategy = hp.contentStrategy ?? ''
  draft.productionSkill = hp.productionSkill ?? ''
  draft.hotspotRelation = hp.hotspotRelation ?? ''
  draft.tags = [...(hp.tags || [])]
  draft.newTag = ''
}

function cancelEdit() {
  editingId.value = null
  editError.value = ''
}

function saveEdit() {
  if (!editingId.value) return
  if (draft.endMs <= draft.startMs) {
    editError.value = '结束时间必须大于起始时间'
    return
  }
  editError.value = ''
  emit('patch', editingId.value, {
    startMs: draft.startMs,
    endMs: draft.endMs,
    title: draft.title,
    productDisplay: draft.productDisplay,
    keyElements: draft.keyElements,
    contentStrategy: draft.contentStrategy,
    productionSkill: draft.productionSkill,
    hotspotRelation: draft.hotspotRelation,
    tags: draft.tags,
  })
  editingId.value = null
}

function addTag() {
  const t = draft.newTag.trim()
  if (!t) return
  if (!draft.tags.includes(t)) draft.tags.push(t)
  draft.newTag = ''
}

function removeTag(tag: string) {
  draft.tags = draft.tags.filter((x) => x !== tag)
}

const pendingDelete = ref<HotspotVo | null>(null)
function onDelete(hp: HotspotVo) {
  pendingDelete.value = hp
}
function closeDelete() {
  pendingDelete.value = null
}
function confirmDelete() {
  const target = pendingDelete.value
  if (!target) return
  emit('remove', target.hotspotId)
  pendingDelete.value = null
}

// ── 评论折叠状态 ──
const commentsOpen = reactive<Record<string, boolean>>({})
const commentsCount = reactive<Record<string, number>>({})
function toggleComments(id: string) {
  commentsOpen[id] = !commentsOpen[id]
}
function onCommentCount(id: string, n: number) {
  commentsCount[id] = n
}

const rangeLabel = computed(() => {
  if (props.rangeStartMs != null && props.rangeEndMs != null) {
    return `选区 ${formatTime(props.rangeStartMs)} – ${formatTime(props.rangeEndMs)}`
  }
  return '全片'
})
</script>

<template>
  <div class="hp-root">
    <!-- 顶部标题 + AI 触发 -->
    <header class="hp-head">
      <div class="hp-title">
        <span class="hp-title-text">爆点标注</span>
        <span class="hp-count">共 {{ props.hotspots.length }} 个</span>
      </div>
      <button
        type="button"
        class="hp-ai-btn"
        :disabled="buttonDisabled"
        @click="onAiClick"
      >
        <Loader2 v-if="buttonDisabled" :size="14" :stroke-width="1.5" class="hp-spin" />
        <Sparkles v-else :size="14" :stroke-width="1.5" />
        <span>{{ props.hotspots.length > 0 ? '重新分析' : 'AI 爆点分析' }}</span>
      </button>
    </header>

    <!-- ===== 分析中 · 大态(对照参考图) ===== -->
    <div v-if="showRunning" class="hp-big-state hp-big-running">
      <div class="hp-big-icon">
        <div class="hp-big-ring">
          <div class="hp-big-ring-inner" />
        </div>
        <Film :size="20" :stroke-width="1.5" class="hp-big-film" />
      </div>
      <h3 class="hp-big-title">智能拉片中</h3>
      <p class="hp-big-sub">{{ props.progressMessage || '正在理解视频的语义和角色的人物线…' }}</p>
      <div class="hp-big-progress">
        <div class="hp-big-progress-track">
          <div class="hp-big-progress-fill" :style="{ width: `${Math.max(2, props.progress)}%` }" />
        </div>
        <span class="hp-big-progress-pct">{{ props.progress }}%</span>
      </div>
      <div class="hp-big-range">{{ rangeLabel }}</div>
    </div>

    <!-- ===== 列表 ===== -->
    <div v-else class="hp-scroll">
      <div v-if="isEmpty" class="hp-empty">
        <Video :size="32" :stroke-width="1.5" />
        <p>暂无爆点</p>
        <p class="hp-empty-sub">点击右上角 AI 爆点分析,或在时间线拖出一段后手动标记</p>
      </div>

      <article
        v-for="hp in props.hotspots"
        :key="hp.hotspotId"
        class="hp-card"
        :class="{ 'hp-card-manual': hp.source === 'manual' }"
      >
        <!-- 卡左侧时间刻度线 -->
        <div class="hp-spine">
          <span class="hp-spine-dot hp-spine-dot-top" />
          <span class="hp-spine-line" />
          <span class="hp-spine-dot hp-spine-dot-bottom" />
        </div>

        <div class="hp-body">
          <!-- ─── 非编辑态 ─── -->
          <template v-if="editingId !== hp.hotspotId">
            <div class="hp-time" @click="emit('seek', hp.startMs)">
              {{ formatTime(hp.startMs) }} - {{ formatTime(hp.endMs) }}
              <span class="hp-source-tag" :data-source="hp.source">{{ hp.source === 'ai' ? 'AI' : '手动' }}</span>
            </div>

            <header class="hp-card-title">
              <span class="hp-avatar">{{ hp.source === 'ai' ? 'VL' : 'M' }}</span>
              <span class="hp-cat">{{ hp.title || hp.category || '爆点' }}</span>
              <span v-if="hp.score != null" class="hp-score">{{ hp.score }}</span>
            </header>

            <template v-if="hp.productDisplay">
              <div class="hp-section-h">产品呈现</div>
              <p class="hp-section-p">{{ hp.productDisplay }}</p>
            </template>

            <template v-if="hp.keyElements">
              <div class="hp-section-h">爆点关键元素</div>
              <p class="hp-section-p">{{ hp.keyElements }}</p>
            </template>

            <template v-if="hp.contentStrategy">
              <div class="hp-section-h">内容策略</div>
              <p class="hp-section-p">{{ hp.contentStrategy }}</p>
            </template>

            <template v-if="hp.productionSkill">
              <div class="hp-section-h">制作技巧</div>
              <p class="hp-section-p">{{ hp.productionSkill }}</p>
            </template>

            <template v-if="hp.hotspotRelation">
              <div class="hp-section-h">爆点关系</div>
              <p class="hp-section-p">{{ hp.hotspotRelation }}</p>
            </template>

            <div v-if="hp.tags && hp.tags.length > 0" class="hp-tags">
              <span
                v-for="(t, idx) in hp.tags"
                :key="t"
                class="hp-chip"
                :style="{ '--chip-color': tagColor(idx) }"
              >
                <span class="hp-chip-dot" />
                {{ t }}
              </span>
            </div>

            <!-- 操作栏 -->
            <div class="hp-toolbar">
              <button type="button" class="hp-tool-btn" @click="toggleComments(hp.hotspotId)">
                <MessageSquare :size="12" :stroke-width="1.5" />
                评论
                <span v-if="commentsCount[hp.hotspotId]" class="hp-tool-badge">
                  {{ commentsCount[hp.hotspotId] }}
                </span>
              </button>
              <button type="button" class="hp-tool-btn" @click="startEdit(hp)">
                <Pencil :size="12" :stroke-width="1.5" /> 编辑
              </button>
              <button type="button" class="hp-tool-btn hp-tool-btn-danger" @click="onDelete(hp)">
                <Trash2 :size="12" :stroke-width="1.5" /> 删除
              </button>
            </div>

            <HotspotCommentList
              :hotspot-id="hp.hotspotId"
              :expanded="!!commentsOpen[hp.hotspotId]"
              :current-user-id="props.currentUserId"
              @count="(n) => onCommentCount(hp.hotspotId, n)"
            />
          </template>

          <!-- ─── 编辑态 ─── -->
          <template v-else>
            <div class="hp-edit-row">
              <label class="hp-edit-label">起</label>
              <input
                type="number"
                step="0.01"
                min="0"
                class="hp-edit-num"
                :value="formatMsInput(draft.startMs)"
                @input="(e) => (draft.startMs = parseMsInput((e.target as HTMLInputElement).value))"
              />
              <label class="hp-edit-label">止</label>
              <input
                type="number"
                step="0.01"
                min="0"
                class="hp-edit-num"
                :value="formatMsInput(draft.endMs)"
                @input="(e) => (draft.endMs = parseMsInput((e.target as HTMLInputElement).value))"
              />
              <span class="hp-edit-unit">秒</span>
            </div>

            <input
              v-model="draft.title"
              class="hp-edit-input"
              placeholder="爆点标题"
            />

            <div class="hp-edit-field">
              <label>产品呈现</label>
              <textarea v-model="draft.productDisplay" rows="2" class="hp-edit-textarea" />
            </div>
            <div class="hp-edit-field">
              <label>爆点关键元素</label>
              <textarea v-model="draft.keyElements" rows="2" class="hp-edit-textarea" />
            </div>
            <div class="hp-edit-field">
              <label>内容策略</label>
              <textarea v-model="draft.contentStrategy" rows="2" class="hp-edit-textarea" />
            </div>
            <div class="hp-edit-field">
              <label>制作技巧</label>
              <textarea v-model="draft.productionSkill" rows="2" class="hp-edit-textarea" />
            </div>
            <div class="hp-edit-field">
              <label>爆点关系</label>
              <textarea v-model="draft.hotspotRelation" rows="2" class="hp-edit-textarea" />
            </div>

            <div class="hp-edit-field">
              <label>标签</label>
              <div class="hp-edit-tags">
                <span
                  v-for="(t, idx) in draft.tags"
                  :key="t"
                  class="hp-chip hp-chip-edit"
                  :style="{ '--chip-color': tagColor(idx) }"
                >
                  <span class="hp-chip-dot" />
                  {{ t }}
                  <button type="button" class="hp-chip-x" @click="removeTag(t)">
                    <X :size="10" :stroke-width="1.5" />
                  </button>
                </span>
                <span class="hp-chip-add">
                  <input
                    v-model="draft.newTag"
                    class="hp-chip-add-input"
                    placeholder="新标签"
                    @keydown.enter.prevent="addTag"
                  />
                  <button type="button" class="hp-chip-add-btn" @click="addTag">
                    <Plus :size="10" :stroke-width="1.5" />
                  </button>
                </span>
              </div>
            </div>

            <p v-if="editError" class="hp-edit-error">{{ editError }}</p>

            <div class="hp-edit-bar">
              <button type="button" class="hp-tool-btn hp-tool-btn-save" @click="saveEdit">
                <Check :size="12" :stroke-width="1.5" /> 保存
              </button>
              <button type="button" class="hp-tool-btn" @click="cancelEdit">
                <X :size="12" :stroke-width="1.5" /> 取消
              </button>
            </div>
          </template>
        </div>
      </article>
    </div>

    <AppDialog
      :open="reparseOpen"
      title="重新分析"
      size="sm"
      @update:open="(v) => !v && closeReparse()"
    >
      <p class="hp-del-msg">
        当前已有 <strong>{{ props.hotspots.length }}</strong> 个爆点，请选择处理方式：
      </p>
      <ul class="hp-reparse-list">
        <li><strong>保留并追加</strong>：旧爆点全部保留，AI 新识别的追加进来（可能重复）。</li>
        <li><strong>清空后重跑</strong>：清掉同区间的旧 AI 爆点再重跑。手动标注不会被删。</li>
      </ul>
      <template #footer>
        <button type="button" class="btn-secondary" @click="closeReparse">取消</button>
        <button type="button" class="btn-secondary" @click="reparseKeep">保留并追加</button>
        <button type="button" class="btn-primary" @click="reparseReplace">清空后重跑</button>
      </template>
    </AppDialog>

    <AppDialog
      :open="pendingDelete != null"
      title="删除爆点"
      size="sm"
      @update:open="(v) => !v && closeDelete()"
    >
      <p v-if="pendingDelete" class="hp-del-msg">
        确认删除爆点
        <strong>{{ pendingDelete.title || pendingDelete.category || '未命名' }}</strong>
        ？删除后无法恢复。
      </p>
      <template #footer>
        <button type="button" class="btn-secondary" @click="closeDelete">取消</button>
        <button type="button" class="btn-danger" @click="confirmDelete">确认删除</button>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.hp-root {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

/* ── 顶部 ── */
.hp-head {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-3);
  border-bottom: 1px solid var(--c-border);
}
.hp-title {
  display: flex;
  align-items: baseline;
  gap: var(--s-2);
  flex: 1;
}
.hp-title-text {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}
.hp-count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}
.hp-ai-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-12);
  font-weight: 600;
  transition: background var(--dur-fast) var(--ease-default);
}
.hp-ai-btn:hover:not(:disabled) { background: var(--c-primary-hover); }
.hp-ai-btn:disabled {
  background: var(--c-border-2);
  cursor: progress;
}
.hp-spin { animation: hp-spin 1s linear infinite; }
@keyframes hp-spin { to { transform: rotate(360deg); } }

/* ── 大态(分析中 / 失败) ── */
.hp-big-state {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-3);
  padding: var(--s-6) var(--s-4);
  text-align: center;
}
.hp-big-running { background: linear-gradient(180deg, var(--c-primary-bg), var(--c-surface)); }
.hp-big-error   { background: rgba(217, 59, 48, 0.04); }

.hp-big-icon {
  position: relative;
  width: 72px;
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.hp-big-icon-error {
  color: var(--c-danger);
}
.hp-big-ring {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  border: 2px solid var(--c-primary-bg);
  border-top-color: var(--c-primary);
  animation: hp-spin 1.2s linear infinite;
}
.hp-big-ring-inner {
  position: absolute;
  inset: 6px;
  border-radius: 50%;
  border: 2px solid transparent;
  border-right-color: var(--c-purple);
  animation: hp-spin 1.8s linear infinite reverse;
}
.hp-big-film {
  position: relative;
  z-index: 1;
  color: var(--c-primary);
}
.hp-big-title {
  font-size: var(--fs-15);
  font-weight: 700;
  color: var(--c-text);
  margin: 0;
}
.hp-big-sub {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  margin: 0;
  max-width: 240px;
  line-height: 1.6;
}
.hp-big-progress {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  width: 200px;
}
.hp-big-progress-track {
  flex: 1;
  height: 4px;
  border-radius: 999px;
  background: var(--c-border);
  overflow: hidden;
}
.hp-big-progress-fill {
  height: 100%;
  background: linear-gradient(90deg, var(--c-primary), var(--c-purple));
  border-radius: 999px;
  transition: width 0.4s var(--ease-default);
}
.hp-big-progress-pct {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-primary);
  font-weight: 600;
  min-width: 2.5em;
  text-align: right;
}
.hp-big-range {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  padding: 2px var(--s-2);
  background: var(--c-bg);
  border-radius: var(--r-sm);
}
.hp-big-retry {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-12);
  font-weight: 600;
}
.hp-big-retry:hover { background: var(--c-primary-hover); }

/* ── 列表滚动 ── */
.hp-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--s-3);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.hp-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-8) var(--s-4);
  color: var(--c-text-3);
  text-align: center;
}
.hp-empty p { font-size: var(--fs-12); margin: 0; }
.hp-empty-sub { font-size: var(--fs-11) !important; color: var(--c-text-3); }

/* ── 卡片 ── */
.hp-card {
  display: flex;
  gap: var(--s-3);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: var(--s-3);
  transition: border-color var(--dur-fast) var(--ease-default), box-shadow var(--dur-fast) var(--ease-default);
}
.hp-card:hover {
  border-color: var(--c-primary);
  box-shadow: var(--sh-2);
}
.hp-card-manual .hp-spine-line {
  background: linear-gradient(180deg, var(--c-info), rgba(44, 123, 196, 0.2));
}
.hp-card-manual .hp-spine-dot { background: var(--c-info); }
.hp-card-manual .hp-avatar { background: var(--c-info); }

.hp-spine {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 12px;
  flex-shrink: 0;
  padding-top: var(--s-1);
}
.hp-spine-dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  background: var(--c-purple);
  opacity: 0.6;
}
.hp-spine-dot-top { border-radius: 2px 2px 1px 1px; }
.hp-spine-dot-bottom { opacity: 1; height: 18px; }
.hp-spine-line {
  flex: 1;
  width: 2px;
  background: linear-gradient(180deg, var(--c-purple), rgba(139, 92, 246, 0.2));
  margin: 4px 0;
}

.hp-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}
.hp-time {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  color: var(--c-text-2);
  cursor: pointer;
}
.hp-time:hover { color: var(--c-primary); }
.hp-source-tag {
  padding: 1px 5px;
  border-radius: 3px;
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.03em;
}
.hp-source-tag[data-source='ai'] {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}
.hp-source-tag[data-source='manual'] {
  background: rgba(44, 123, 196, 0.12);
  color: var(--c-info);
}

.hp-card-title {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}
.hp-avatar {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--c-purple);
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.hp-cat {
  flex: 1;
  font-size: var(--fs-14);
  font-weight: 700;
  color: var(--c-text);
}
.hp-score {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-warning);
  background: rgba(232, 146, 0, 0.12);
  padding: 2px 6px;
  border-radius: var(--r-sm);
}

.hp-section-h {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text);
  margin-top: var(--s-1);
}
.hp-section-p {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.6;
  margin: 0;
}

.hp-tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-1);
  margin-top: var(--s-2);
}
.hp-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px var(--s-2);
  border-radius: 999px;
  font-size: var(--fs-11);
  color: var(--chip-color, var(--c-primary));
  background: color-mix(in srgb, var(--chip-color, var(--c-primary)) 12%, transparent);
}
.hp-chip-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--chip-color, var(--c-primary));
}

/* ── 卡片操作栏 ── */
.hp-toolbar {
  display: flex;
  gap: var(--s-1);
  margin-top: var(--s-1);
  padding-top: var(--s-2);
  border-top: 1px dashed var(--c-border);
}
.hp-tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  transition: color var(--dur-fast) var(--ease-default), background var(--dur-fast) var(--ease-default);
}
.hp-tool-btn:hover { color: var(--c-text); background: var(--c-bg); }
.hp-tool-btn-danger:hover { color: var(--c-danger); background: rgba(217, 59, 48, 0.06); }
.hp-tool-btn-save { color: var(--c-success); }
.hp-tool-badge {
  display: inline-block;
  min-width: 14px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: 9px;
  font-weight: 700;
  text-align: center;
}

/* ── 编辑态 ── */
.hp-edit-row {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-11);
}
.hp-edit-label { color: var(--c-text-3); }
.hp-edit-unit { color: var(--c-text-3); font-size: var(--fs-11); }
.hp-edit-num {
  width: 70px;
  padding: 3px 6px;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  color: var(--c-text);
}
.hp-edit-num:focus { outline: none; border-color: var(--c-primary); }
.hp-edit-input {
  padding: var(--s-1) var(--s-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  font-size: var(--fs-14);
  font-weight: 700;
  color: var(--c-text);
}
.hp-edit-input:focus { outline: none; border-color: var(--c-primary); }
.hp-edit-field {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.hp-edit-field > label {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
}
.hp-edit-textarea {
  padding: var(--s-1) var(--s-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  font-size: var(--fs-12);
  color: var(--c-text);
  font-family: inherit;
  line-height: 1.5;
  resize: vertical;
}
.hp-edit-textarea:focus { outline: none; border-color: var(--c-primary); }
.hp-edit-tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-1);
}
.hp-chip-edit {
  padding-right: 4px;
}
.hp-chip-x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  color: var(--chip-color);
  opacity: 0.7;
}
.hp-chip-x:hover { opacity: 1; background: rgba(0, 0, 0, 0.08); }
.hp-chip-add {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 1px 4px 1px var(--s-2);
  border-radius: 999px;
  border: 1px dashed var(--c-border-2);
  font-size: var(--fs-11);
  color: var(--c-text-3);
}
.hp-chip-add-input {
  width: 70px;
  border: none;
  background: transparent;
  outline: none;
  font-size: var(--fs-11);
  color: var(--c-text);
}
.hp-chip-add-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  color: var(--c-text-3);
}
.hp-chip-add-btn:hover { color: var(--c-primary); }
.hp-edit-bar {
  display: flex;
  gap: var(--s-1);
  margin-top: var(--s-1);
  padding-top: var(--s-2);
  border-top: 1px dashed var(--c-border);
}
.hp-edit-error {
  margin: 0;
  font-size: var(--fs-11);
  color: var(--c-danger);
}
.hp-del-msg {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.6;
}
.hp-del-msg strong {
  color: var(--c-primary);
  font-weight: 600;
}
.hp-reparse-list {
  margin: var(--s-2) 0 0;
  padding-left: var(--s-4);
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.7;
}
.hp-reparse-list strong {
  color: var(--c-text);
  font-weight: 600;
}
</style>
