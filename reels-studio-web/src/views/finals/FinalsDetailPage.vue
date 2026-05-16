<script setup lang="ts">
import { ref, computed, watch, onBeforeUnmount, nextTick, shallowRef } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery } from '@tanstack/vue-query'
import {
  ArrowLeft, Film, ExternalLink, Star, Clock, FileText, Send, Loader2,
} from 'lucide-vue-next'
import type Player from 'video.js/dist/types/player'
import { getFinals } from '@/api/finals'
import { getScript } from '@/api/script'
import StatusBadge from '@/components/common/StatusBadge.vue'
import SubmitReviewDialog from '@/views/review/SubmitReviewDialog.vue'
import dayjs from 'dayjs'

const route  = useRoute()
const router = useRouter()
const finalsId = computed(() => Number(route.params.id))

// ── Data ─────────────────────────────────────────────────────────────────────
const { data: finals, isLoading, isError } = useQuery({
  queryKey: computed(() => ['finals-detail', finalsId.value]),
  queryFn: () => getFinals(finalsId.value).then(r => r.data.data),
  enabled: computed(() => finalsId.value > 0),
})

const { data: script } = useQuery({
  queryKey: computed(() => ['script', finals.value?.scriptId]),
  queryFn: () => getScript(finals.value!.scriptId!).then(r => r.data.data),
  enabled: computed(() => finals.value?.scriptId != null),
})

// ── Video.js ─────────────────────────────────────────────────────────────────
type VjsModule = typeof import('video.js')
let vjsPromise: Promise<VjsModule> | null = null
function loadVjs() {
  if (!vjsPromise) {
    vjsPromise = Promise.all([
      import('video.js'),
      import('video.js/dist/video-js.css'),
    ]).then(([m]) => m)
  }
  return vjsPromise
}

const videoEl   = ref<HTMLVideoElement | null>(null)
const player    = shallowRef<Player | null>(null)

async function mountPlayer() {
  const f = finals.value
  if (!f?.videoUrl) return
  await nextTick()
  if (!videoEl.value) return
  if (player.value) {
    if (!player.value.paused() && !player.value.ended()) return
    player.value.src({ src: f.videoUrl, type: f.videoFormat ? `video/${f.videoFormat}` : 'video/mp4' })
    return
  }
  const { default: videojs } = await loadVjs()
  if (!videoEl.value) return
  player.value = videojs(videoEl.value, {
    controls: true,
    preload: 'metadata',
    fill: true,
    playbackRates: [0.5, 0.75, 1, 1.25, 1.5, 2],
    poster: f.coverUrl ?? undefined,
    sources: [{ src: f.videoUrl, type: f.videoFormat ? `video/${f.videoFormat}` : 'video/mp4' }],
  })
}

watch(() => finals.value?.videoUrl, () => mountPlayer(), { immediate: true })

onBeforeUnmount(() => {
  player.value?.dispose()
  player.value = null
})

// ── Helpers ───────────────────────────────────────────────────────────────────
function fmtDuration(sec: number | null): string {
  if (!sec) return '--'
  const m = Math.floor(sec / 60)
  const s = sec % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

function fmtDate(iso: string): string {
  return dayjs(iso).format('YYYY-MM-DD HH:mm')
}

const statusLabel: Record<string, string> = {
  draft: '草稿', pending_review: '待审核', in_review: '审核中',
  approved: '已通过', rejected: '已拒绝', published: '已发布', archived: '已归档',
}

// ── Submit Review Dialog ───────────────────────────────────────────────────────
const submitOpen = ref(false)
const canSubmit  = computed(() => {
  const s = finals.value?.status
  return s === 'draft' || s === 'rejected'
})
</script>

<template>
  <div class="fdp">
    <!-- ── Header ── -->
    <header class="fdp-head">
      <button class="fdp-back" @click="router.back()">
        <ArrowLeft :size="16" :stroke-width="1.5" />
        <span>返回</span>
      </button>
      <div class="fdp-head-title">
        <Film :size="16" :stroke-width="1.5" class="fdp-head-icon" />
        <span>{{ finals?.title ?? '加载中…' }}</span>
        <StatusBadge v-if="finals" :status="finals.status" :label="statusLabel[finals.status]" />
      </div>
      <div class="fdp-head-actions">
        <button
          v-if="finals?.currentReviewId"
          class="btn-secondary"
          @click="router.push({ name: 'review-detail', params: { id: finals.currentReviewId } })"
        >
          <ExternalLink :size="13" :stroke-width="1.5" />
          查看审核
        </button>
        <button
          v-if="canSubmit"
          class="btn-primary"
          @click="submitOpen = true"
        >
          <Send :size="13" :stroke-width="1.5" />
          提交审核
        </button>
      </div>
    </header>

    <!-- ── Loading / Error ── -->
    <div v-if="isLoading" class="fdp-center">
      <Loader2 :size="24" :stroke-width="1.5" class="fdp-spin" />
      <span>加载中…</span>
    </div>
    <div v-else-if="isError" class="fdp-center fdp-center--error">加载失败，请刷新重试</div>

    <!-- ── Body ── -->
    <div v-else-if="finals" class="fdp-body">
      <!-- Left: video player -->
      <section class="fdp-player-col">
        <div class="fdp-player-wrap" :class="{ 'fdp-player-wrap--empty': !finals.videoUrl }">
          <video
            v-if="finals.videoUrl"
            ref="videoEl"
            class="video-js vjs-default-skin fdp-player"
          />
          <div v-else class="fdp-player-placeholder">
            <Film :size="40" :stroke-width="1.25" />
            <span>视频不可用</span>
          </div>
        </div>
      </section>

      <!-- Right: metadata -->
      <aside class="fdp-meta-col">
        <!-- Description -->
        <div v-if="finals.description" class="fdp-card fdp-desc">
          <p class="fdp-desc-text">{{ finals.description }}</p>
        </div>

        <!-- Key info -->
        <div class="fdp-card fdp-info-grid">
          <div class="fdp-info-row">
            <span class="fdp-info-label">时长</span>
            <span class="fdp-info-val">
              <Clock :size="12" :stroke-width="1.5" />
              {{ fmtDuration(finals.durationSeconds) }}
            </span>
          </div>
          <div class="fdp-info-row">
            <span class="fdp-info-label">格式</span>
            <span class="fdp-info-val">{{ finals.videoFormat?.toUpperCase() ?? '--' }}</span>
          </div>
          <div class="fdp-info-row">
            <span class="fdp-info-label">发布次数</span>
            <span class="fdp-info-val">{{ finals.publishCount }}</span>
          </div>
          <div class="fdp-info-row">
            <span class="fdp-info-label">创建人</span>
            <span class="fdp-info-val">{{ finals.createdBy.name }}</span>
          </div>
          <div class="fdp-info-row">
            <span class="fdp-info-label">创建时间</span>
            <span class="fdp-info-val">{{ fmtDate(finals.createdAt) }}</span>
          </div>
          <div v-if="finals.latestReviewScore" class="fdp-info-row">
            <span class="fdp-info-label">评分</span>
            <span class="fdp-info-val fdp-stars">
              <Star
                v-for="n in 5"
                :key="n"
                :size="12"
                :stroke-width="1.5"
                :fill="finals.latestReviewScore >= n ? 'currentColor' : 'none'"
                :class="{ 'fdp-star--on': finals.latestReviewScore >= n }"
              />
            </span>
          </div>
        </div>

        <!-- Associated script -->
        <div v-if="script" class="fdp-card fdp-script-card">
          <div class="fdp-script-head">
            <FileText :size="14" :stroke-width="1.5" />
            <span class="fdp-script-label">关联脚本</span>
          </div>
          <button
            class="fdp-script-link"
            @click="router.push({ name: 'script-editor', params: { id: script.id } })"
          >
            {{ script.title }}
            <ExternalLink :size="12" :stroke-width="1.5" />
          </button>
          <div class="fdp-script-meta">
            版本 {{ finals.scriptVersion ?? script.currentVersion }} ·
            {{ script.shotCount }} 个分镜
          </div>
        </div>

        <!-- Review status -->
        <div v-if="finals.currentReviewId" class="fdp-card fdp-review-card">
          <div class="fdp-review-head">当前审核</div>
          <div class="fdp-review-status">
            <StatusBadge :status="finals.status" :label="statusLabel[finals.status]" />
          </div>
          <button
            class="fdp-review-link btn-secondary"
            @click="router.push({ name: 'review-detail', params: { id: finals.currentReviewId } })"
          >
            <ExternalLink :size="13" :stroke-width="1.5" />
            进入审核页
          </button>
        </div>
      </aside>
    </div>

    <!-- Submit review dialog -->
    <SubmitReviewDialog
      v-if="finals"
      v-model:open="submitOpen"
      :target-id="finals.id"
      target-type="final"
      :target-name="finals.title"
      :target-title="finals.title"
    />
  </div>
</template>

<style scoped>
.fdp {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--c-bg);
  overflow: hidden;
}

/* ── Header ── */
.fdp-head {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: 0 var(--s-5);
  height: 52px;
  flex-shrink: 0;
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
}

.fdp-back {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  border: none;
  background: transparent;
  color: var(--c-text-2);
  font-size: var(--fs-13);
  border-radius: var(--r-sm);
  cursor: pointer;
  flex-shrink: 0;
  transition: all var(--dur-fast);
}
.fdp-back:hover { background: var(--c-overlay-soft); color: var(--c-text); }

.fdp-head-title {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  flex: 1;
  min-width: 0;
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fdp-head-icon { color: var(--c-text-3); flex-shrink: 0; }

.fdp-head-actions {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  flex-shrink: 0;
}

/* ── Center loading/error ── */
.fdp-center {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-14);
}
.fdp-center--error { color: var(--c-danger); }
.fdp-spin { animation: spin 1s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ── Body ── */
.fdp-body {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}

/* ── Player col ── */
.fdp-player-col {
  flex: 1;
  min-width: 0;
  padding: var(--s-5);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.fdp-player-wrap {
  flex: 1;
  min-height: 0;
  background: #000;
  border-radius: var(--r-lg);
  overflow: hidden;
}

.fdp-player-wrap--empty {
  background: var(--c-surface-2);
  display: flex;
  align-items: center;
  justify-content: center;
}

.fdp-player {
  width: 100%;
  height: 100%;
}

.fdp-player-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
}

/* ── Meta col ── */
.fdp-meta-col {
  width: 300px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  padding: var(--s-5) var(--s-5) var(--s-5) 0;
  overflow-y: auto;
}

.fdp-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: var(--s-4);
}

/* Description */
.fdp-desc-text {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  line-height: 1.6;
  margin: 0;
}

/* Info grid */
.fdp-info-grid { display: grid; gap: var(--s-3); }
.fdp-info-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-2);
}
.fdp-info-label {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  flex-shrink: 0;
}
.fdp-info-val {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-13);
  color: var(--c-text);
  font-weight: 500;
}
.fdp-stars { gap: 2px; }
.fdp-star--on { color: var(--c-primary); }

/* Script card */
.fdp-script-head {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-12);
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  margin-bottom: var(--s-2);
}
.fdp-script-link {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-13);
  color: var(--c-primary);
  font-weight: 500;
  border: none;
  background: transparent;
  cursor: pointer;
  padding: 0;
  text-align: left;
  transition: opacity var(--dur-fast);
}
.fdp-script-link:hover { opacity: 0.75; }
.fdp-script-meta { margin-top: var(--s-1); font-size: var(--fs-12); color: var(--c-text-3); }

/* Review card */
.fdp-review-head {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.05em;
  margin-bottom: var(--s-2);
}
.fdp-review-status { margin-bottom: var(--s-3); }
.fdp-review-link {
  width: 100%;
  justify-content: center;
}
</style>
