<script setup lang="ts">
/**
 * 成片审核 · 视频-脚本分镜时间同步面板
 *
 * 脚本 shot 只有 params.duration(秒),没有独立 start/end 时间戳。
 * 这里按分镜顺序累加 duration 推出 [start, end] 区间,
 * 视频 currentTime 落在区间内 → 高亮该分镜 + 自动滚入视口 + 自动展开完整详情。
 * 点击分镜触发 seek 事件,父组件把视频跳到该镜的 start。
 *
 * 排版策略:
 *   - 头部:脚本标题 + 元信息 chip 行(分镜数/总时长/总字数/版本)
 *   - 非激活镜:紧凑预览(编号 + 范围 + title + 一行摘要)
 *   - 激活镜:自动展开 → 口播全文 + 画面描述 + 备注 + 参数 chip + 关联素材
 */
import { computed, ref, watch, nextTick } from 'vue'
import { Film, Mic, Image as ImageIcon, StickyNote, Link2 } from 'lucide-vue-next'
import type { Shot, ScriptDetailDTO } from '@/types/script'

const props = defineProps<{
  shots: Shot[]
  currentTime: number
  /** 关联脚本标题,展示在面板头部 */
  scriptTitle?: string | null
  /** 可选:脚本完整详情,用于头部元信息展示(分镜数/总时长/总字数/版本) */
  scriptDetail?: ScriptDetailDTO | null
}>()

const emit = defineEmits<{
  (e: 'seek', seconds: number): void
}>()

/** 累加 duration 出每镜的 [start, end](秒)。 */
const ranges = computed(() => {
  const acc: Array<{ start: number; end: number }> = []
  let cursor = 0
  for (const shot of props.shots) {
    const dur = Number(shot.params?.duration) || 0
    acc.push({ start: cursor, end: cursor + dur })
    cursor += dur
  }
  return acc
})

/** currentTime 落在哪一镜内 · -1 表示无。最后一镜包含右端点(避免视频播完找不到高亮)。 */
const activeIndex = computed(() => {
  const t = props.currentTime
  const r = ranges.value
  if (!r.length) return -1
  for (let i = 0; i < r.length; i++) {
    const { start, end } = r[i]
    const isLast = i === r.length - 1
    if (t >= start && (isLast ? t <= end + 0.5 : t < end)) return i
  }
  return -1
})

function fmtTime(sec: number): string {
  const m = Math.floor(sec / 60)
  const s = Math.floor(sec % 60)
  return `${m}:${s.toString().padStart(2, '0')}`
}

function fmtDuration(sec: number): string {
  if (!sec) return '—'
  if (sec < 60) return `${Math.round(sec)}s`
  const m = Math.floor(sec / 60)
  const s = Math.round(sec % 60)
  return s === 0 ? `${m}分` : `${m}分${s}秒`
}

function onClickShot(i: number) {
  const r = ranges.value[i]
  if (!r) return
  emit('seek', r.start)
}

/** 活跃镜变化时,让该分镜 scrollIntoView · 避免用户手动滚。 */
const rootEl = ref<HTMLElement | null>(null)
watch(activeIndex, async (i) => {
  if (i < 0 || !rootEl.value) return
  await nextTick()
  const el = rootEl.value.querySelector<HTMLElement>(`[data-shot-index="${i}"]`)
  if (el) el.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
})

/** 判断 params 中是否有任意一个非空字段,避免渲染空的 chip 行 */
function hasAnyParam(shot: Shot): boolean {
  const p = shot.params
  if (!p) return false
  return Boolean((p.scene ?? '').trim() || (p.camera ?? '').trim()
              || (p.sfx ?? '').trim()  || (p.props ?? '').trim())
}
</script>

<template>
  <section class="sst">
    <header class="sst-head">
      <div class="sst-head-top">
        <Film :size="13" :stroke-width="1.5" class="sst-head-icon" />
        <span class="sst-head-label">关联脚本</span>
        <span v-if="scriptTitle" class="sst-head-title" :title="scriptTitle">{{ scriptTitle }}</span>
      </div>
      <div v-if="scriptDetail" class="sst-head-meta">
        <span class="sst-meta-chip" title="分镜数">
          <span class="sst-meta-num">{{ scriptDetail.shotCount ?? shots.length }}</span>
          <span class="sst-meta-unit">镜</span>
        </span>
        <span class="sst-meta-chip" title="总时长">
          <span class="sst-meta-num">{{ fmtDuration(scriptDetail.totalDuration ?? 0) }}</span>
        </span>
        <span class="sst-meta-chip" title="总字数">
          <span class="sst-meta-num">{{ scriptDetail.wordCount ?? 0 }}</span>
          <span class="sst-meta-unit">字</span>
        </span>
        <span v-if="scriptDetail.currentVersion" class="sst-meta-chip sst-meta-chip--ver" title="当前版本">
          v{{ scriptDetail.currentVersion }}
        </span>
      </div>
    </header>

    <div v-if="!shots.length" class="sst-empty">
      <span>脚本暂无分镜内容</span>
    </div>

    <ol v-else ref="rootEl" class="sst-list">
      <li
        v-for="(shot, i) in shots"
        :key="shot.index ?? i"
        :data-shot-index="i"
        class="sst-shot"
        :class="{ 'is-active': activeIndex === i }"
        role="button"
        tabindex="0"
        :title="`跳转到 ${fmtTime(ranges[i].start)}`"
        @click="onClickShot(i)"
        @keydown.enter.prevent="onClickShot(i)"
        @keydown.space.prevent="onClickShot(i)"
      >
        <div class="sst-shot-top">
          <span class="sst-shot-badge">{{ i + 1 }}</span>
          <span class="sst-shot-range">
            {{ fmtTime(ranges[i].start) }} – {{ fmtTime(ranges[i].end) }}
          </span>
          <span v-if="shot.title" class="sst-shot-title">{{ shot.title }}</span>
        </div>

        <!-- 激活镜:展开完整详情;非激活:保持紧凑一行摘要 -->
        <template v-if="activeIndex === i">
          <div v-if="shot.voiceover" class="sst-det-block">
            <div class="sst-det-label">
              <Mic :size="11" :stroke-width="1.75" />口播
            </div>
            <p class="sst-det-text">{{ shot.voiceover }}</p>
          </div>

          <div v-if="shot.visual" class="sst-det-block">
            <div class="sst-det-label">
              <ImageIcon :size="11" :stroke-width="1.75" />画面
            </div>
            <p class="sst-det-text sst-det-text--muted">{{ shot.visual }}</p>
          </div>

          <div v-if="shot.notes" class="sst-det-block">
            <div class="sst-det-label">
              <StickyNote :size="11" :stroke-width="1.75" />备注
            </div>
            <p class="sst-det-text sst-det-text--muted">{{ shot.notes }}</p>
          </div>

          <div v-if="hasAnyParam(shot)" class="sst-param-chips">
            <span v-if="shot.params.scene" class="sst-param-chip">
              <span class="sst-param-key">场景</span>
              <span class="sst-param-val">{{ shot.params.scene }}</span>
            </span>
            <span v-if="shot.params.camera" class="sst-param-chip">
              <span class="sst-param-key">运镜</span>
              <span class="sst-param-val">{{ shot.params.camera }}</span>
            </span>
            <span v-if="shot.params.sfx" class="sst-param-chip">
              <span class="sst-param-key">音效</span>
              <span class="sst-param-val">{{ shot.params.sfx }}</span>
            </span>
            <span v-if="shot.params.props" class="sst-param-chip">
              <span class="sst-param-key">道具</span>
              <span class="sst-param-val">{{ shot.params.props }}</span>
            </span>
          </div>

          <div v-if="shot.assetRefs && shot.assetRefs.length > 0" class="sst-det-block">
            <div class="sst-det-label">
              <Link2 :size="11" :stroke-width="1.75" />关联素材
            </div>
            <div class="sst-asset-chips">
              <span
                v-for="(ref, ri) in shot.assetRefs"
                :key="ri"
                class="sst-asset-chip"
                :title="ref.assetId"
              >
                {{ ref.label || ref.assetId }}<span v-if="ref.range" class="sst-asset-range">@{{ ref.range }}</span>
              </span>
            </div>
          </div>
        </template>
        <template v-else>
          <p v-if="shot.voiceover" class="sst-shot-voiceover">{{ shot.voiceover }}</p>
          <p v-else-if="shot.visual" class="sst-shot-visual">{{ shot.visual }}</p>
        </template>
      </li>
    </ol>
  </section>
</template>

<style scoped>
.sst {
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  overflow: hidden;
}

.sst-head {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  border-bottom: 1px solid var(--c-border);
  background: color-mix(in srgb, var(--c-surface-subtle, var(--c-bg)) 60%, transparent);
}

.sst-head-top {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-12);
}
.sst-head-icon { color: var(--c-text-3); }
.sst-head-label {
  font-weight: 600;
  color: var(--c-text-2);
  letter-spacing: 0.02em;
}
.sst-head-title {
  flex: 1;
  min-width: 0;
  color: var(--c-text-3);
  font-size: var(--fs-11);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sst-head-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  font-size: var(--fs-10);
}
.sst-meta-chip {
  display: inline-flex;
  align-items: baseline;
  gap: 2px;
  padding: 2px 8px;
  border-radius: var(--r-sm);
  background: color-mix(in srgb, var(--c-text-3) 10%, transparent);
  color: var(--c-text-2);
  line-height: 1.4;
  font-variant-numeric: tabular-nums;
}
.sst-meta-num { font-weight: 600; color: var(--c-text); font-size: var(--fs-11); }
.sst-meta-unit { color: var(--c-text-3); }
.sst-meta-chip--ver {
  background: color-mix(in srgb, var(--c-primary) 12%, transparent);
  color: var(--c-primary);
  font-weight: 600;
}

.sst-empty {
  padding: var(--s-5) var(--s-4);
  color: var(--c-text-3);
  font-size: var(--fs-12);
  text-align: center;
}

.sst-list {
  flex: 1;
  list-style: none;
  margin: 0;
  padding: var(--s-2) 0;
  overflow-y: auto;
  max-height: 360px;
}

.sst-shot {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: var(--s-2) var(--s-4);
  border-left: 2px solid transparent;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s;
}
.sst-shot:hover {
  background: color-mix(in srgb, var(--c-primary) 5%, transparent);
}
.sst-shot:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: -2px;
}
.sst-shot.is-active {
  background: color-mix(in srgb, var(--c-primary) 9%, transparent);
  border-left-color: var(--c-primary);
  padding-top: var(--s-3);
  padding-bottom: var(--s-3);
  gap: var(--s-2);
}

.sst-shot-top {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-11);
}
.sst-shot-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  font-size: var(--fs-10);
  font-weight: 600;
  color: var(--c-text-3);
  background: color-mix(in srgb, var(--c-text-3) 12%, transparent);
  border-radius: var(--r-sm);
}
.sst-shot.is-active .sst-shot-badge {
  color: #fff;
  background: var(--c-primary);
}
.sst-shot-range {
  font-variant-numeric: tabular-nums;
  color: var(--c-text-3);
  letter-spacing: 0.02em;
}
.sst-shot.is-active .sst-shot-range { color: var(--c-primary); font-weight: 500; }
.sst-shot-title {
  flex: 1;
  min-width: 0;
  color: var(--c-text-2);
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 紧凑态(非激活)一行摘要 */
.sst-shot-voiceover,
.sst-shot-visual {
  margin: 0;
  font-size: var(--fs-12);
  line-height: 1.55;
  color: var(--c-text-2);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.sst-shot-visual { color: var(--c-text-3); font-style: italic; }

/* ===== 激活镜详情展开 ===== */
.sst-det-block {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding-top: 2px;
}

.sst-det-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-10);
  font-weight: 600;
  color: var(--c-text-3);
  letter-spacing: 0.03em;
}

.sst-det-text {
  margin: 0;
  font-size: var(--fs-12);
  line-height: 1.6;
  color: var(--c-text);
  word-break: break-word;
  white-space: pre-wrap;
}
.sst-det-text--muted { color: var(--c-text-2); }

/* 参数 chip 行 */
.sst-param-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding-top: 2px;
}
.sst-param-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  font-size: var(--fs-10);
  border-radius: var(--r-sm);
  background: color-mix(in srgb, var(--c-text-3) 8%, transparent);
  line-height: 1.5;
  max-width: 100%;
}
.sst-param-key {
  color: var(--c-text-3);
  font-weight: 600;
  flex-shrink: 0;
}
.sst-param-val {
  color: var(--c-text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 关联素材 chip */
.sst-asset-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.sst-asset-chip {
  display: inline-flex;
  align-items: baseline;
  gap: 2px;
  padding: 2px 8px;
  font-size: var(--fs-10);
  border-radius: var(--r-sm);
  background: color-mix(in srgb, var(--c-primary) 10%, transparent);
  color: var(--c-primary);
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sst-asset-range { color: color-mix(in srgb, var(--c-primary) 70%, var(--c-text-3)); font-variant-numeric: tabular-nums; }
</style>
