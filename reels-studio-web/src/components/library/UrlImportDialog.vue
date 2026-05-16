<script setup lang="ts">
import { computed, ref, watch, onBeforeUnmount } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'
import {
  Link2,
  CheckCircle2,
  AlertCircle,
  Loader2,
  Music2,
  Heart,
  Video,
  Globe,
  Download,
  Sparkles,
} from 'lucide-vue-next'
import { AppDialog, AppSelect } from '@/components/primitives'
import { importUrl } from '@/api/asset-upload'
import type { FolderTreeNodeDTO } from '@/types/library'

interface Props {
  open: boolean
  libraryId: number | null
  defaultFolderId?: number | null
  folders?: FolderTreeNodeDTO[]
}

const props = withDefaults(defineProps<Props>(), {
  defaultFolderId: null,
  folders: () => [],
})

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'done'): void
}>()

type EntryStatus = 'pending' | 'submitting' | 'success' | 'failed' | 'invalid'
type PlatformKey = 'douyin' | 'xhs' | 'bilibili' | 'weibo' | 'generic'

interface Entry {
  raw: string
  url: string | null
  platform: PlatformKey | null
  status: EntryStatus
  message: string | null
  assetId?: string
}

const text = ref('')
const folderId = ref<number | null>(props.defaultFolderId)
const submitting = ref(false)
const textareaRef = ref<HTMLTextAreaElement | null>(null)
const queryClient = useQueryClient()

watch(
  () => props.open,
  (next) => {
    if (next) {
      text.value = ''
      folderId.value = props.defaultFolderId
      submitting.value = false
      liveEntries.value = []
      summary.value = null
      window.addEventListener('keydown', onKeyDown)
      setTimeout(() => textareaRef.value?.focus(), 80)
    } else {
      window.removeEventListener('keydown', onKeyDown)
    }
  },
)

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeyDown)
})

function onKeyDown(e: KeyboardEvent) {
  if (!props.open) return
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') {
    e.preventDefault()
    onSubmit()
  }
}

const URL_REGEX = /https?:\/\/[^\s]+/i

function detectPlatform(url: string): PlatformKey {
  const u = url.toLowerCase()
  if (u.includes('douyin.com') || u.includes('iesdouyin')) return 'douyin'
  if (u.includes('xiaohongshu.com') || u.includes('xhslink.com')) return 'xhs'
  if (u.includes('bilibili.com') || u.includes('b23.tv')) return 'bilibili'
  if (u.includes('weibo.com') || u.includes('weibo.cn')) return 'weibo'
  return 'generic'
}

const platformMeta: Record<PlatformKey, { label: string; icon: unknown }> = {
  douyin:   { label: '抖音',   icon: Music2 },
  xhs:      { label: '小红书', icon: Heart },
  bilibili: { label: 'B 站',   icon: Video },
  weibo:    { label: '微博',   icon: Globe },
  generic:  { label: '通用',   icon: Link2 },
}

const entries = computed<Entry[]>(() => {
  const lines = text.value.split(/\r?\n/).map((s) => s.trim()).filter(Boolean)
  return lines.map((raw): Entry => {
    const m = raw.match(URL_REGEX)
    if (!m) {
      return {
        raw,
        url: null,
        platform: null,
        status: 'invalid',
        message: '未识别到合法 URL',
      }
    }
    return {
      raw,
      url: m[0],
      platform: detectPlatform(m[0]),
      status: 'pending',
      message: null,
    }
  })
})

const validCount = computed(() => entries.value.filter((e) => e.status !== 'invalid').length)

/** 汇总每个平台的条数,展示在绿色 summary 栏里 */
const platformSummary = computed(() => {
  const counts = new Map<PlatformKey, number>()
  for (const e of entries.value) {
    if (!e.platform || e.status === 'invalid') continue
    counts.set(e.platform, (counts.get(e.platform) ?? 0) + 1)
  }
  return Array.from(counts.entries()).map(([k, v]) => ({
    label: platformMeta[k].label,
    count: v,
  }))
})

const invalidEntries = computed(() => entries.value.filter((e) => e.status === 'invalid'))

const liveEntries = ref<Entry[]>([])
const summary = ref<{ done: number; failed: number } | null>(null)

async function onSubmit() {
  if (!props.libraryId || validCount.value === 0 || submitting.value) return
  liveEntries.value = entries.value.map((e) => ({ ...e }))
  summary.value = null
  submitting.value = true

  let done = 0
  let failed = 0
  for (let i = 0; i < liveEntries.value.length; i++) {
    const e = liveEntries.value[i]
    if (e.status === 'invalid' || !e.url) continue
    e.status = 'submitting'
    try {
      const res = await importUrl({
        url: e.url,
        libraryId: props.libraryId,
        folderId: folderId.value,
      })
      e.status = 'success'
      e.message = '已入库 · 等待 capture worker 拉取'
      e.assetId = res.data.data.assetId
      done++
    } catch (err) {
      e.status = 'failed'
      e.message = err instanceof Error ? err.message : '导入失败'
      failed++
    }
  }

  submitting.value = false
  summary.value = { done, failed }
  queryClient.invalidateQueries({ queryKey: ['assets'] })
  if (failed === 0 && done > 0) {
    emit('done')
    setTimeout(() => emit('close'), 600)
  }
}

const folderOptions = computed(() => {
  const opts: { label: string; value: number | null; description?: string }[] = [
    { label: '根目录(不放入文件夹)', value: null },
  ]
  const depthOf = new Map<number, number>()
  for (const n of props.folders) {
    const d = n.parentId == null ? 0 : (depthOf.get(n.parentId) ?? 0) + 1
    depthOf.set(n.id, d)
    const indent = '\u00A0\u00A0'.repeat(d)
    opts.push({
      label: `${indent}${n.name}`,
      value: n.id,
      description: `${n.assetCount} 条素材`,
    })
  }
  return opts
})

const showLive = computed(() => liveEntries.value.length > 0)

function onOpenChange(v: boolean) {
  if (!v && !submitting.value) emit('close')
}
</script>

<template>
  <AppDialog
    :open="props.open"
    size="lg"
    title="URL 导入"
    description="粘贴一个或多个分享链接，按 Ctrl+Enter 快速提交"
    @update:open="onOpenChange"
  >
    <template #hero>
      <Link2 :size="24" :stroke-width="1.5" />
    </template>

    <form class="ui-body" @submit.prevent="onSubmit">
      <p class="ui-desc">
        粘贴视频链接，系统自动下载和解析。支持抖音、小红书、B站、快手等主流平台。
      </p>

      <textarea
        ref="textareaRef"
        v-model="text"
        class="ui-ta"
        rows="6"
        spellcheck="false"
        :disabled="submitting"
        placeholder="https://v.douyin.com/iR5xN3Y2/&#10;https://www.xiaohongshu.com/explore/66a1b2c3"
      />

      <div class="ui-grid">
        <AppSelect
          v-model="folderId"
          label="保存到文件夹"
          :options="folderOptions"
          :disabled="submitting"
        />
        <div class="ui-ai">
          <label class="ui-ai__label">AI 分析</label>
          <div class="ui-ai__card">
            <Sparkles :size="14" :stroke-width="1.5" class="ui-ai__icon" />
            <span>导入后需手动触发 · 右键素材 → AI 素材理解</span>
          </div>
        </div>
      </div>

      <div v-if="validCount > 0 && !summary" class="ui-summary ui-summary--ok">
        <CheckCircle2 :size="16" :stroke-width="2" />
        <span>
          已解析 <strong>{{ validCount }}</strong> 条有效链接:
          <template v-for="(p, i) in platformSummary" :key="p.label">
            <strong>{{ p.count }} 条{{ p.label }}</strong>
            <span v-if="i < platformSummary.length - 1"> · </span>
          </template>
        </span>
      </div>

      <div v-if="invalidEntries.length > 0 && !summary" class="ui-summary ui-summary--bad">
        <AlertCircle :size="16" :stroke-width="2" />
        <span>{{ invalidEntries.length }} 条未识别到合法 URL</span>
      </div>

      <!-- 提交进行中/结束:显示实时进度列表 -->
      <ul v-if="showLive" class="ui-list">
        <li
          v-for="(e, idx) in liveEntries"
          :key="`${idx}-${e.raw}`"
          class="ui-item"
          :class="`ui-item--${e.status}`"
        >
          <div class="ui-item__icon">
            <Loader2
              v-if="e.status === 'submitting'"
              :size="14"
              :stroke-width="1.75"
              class="ui-spin"
            />
            <CheckCircle2
              v-else-if="e.status === 'success'"
              :size="14"
              :stroke-width="1.75"
              class="ui-pop"
            />
            <AlertCircle
              v-else-if="e.status === 'failed' || e.status === 'invalid'"
              :size="14"
              :stroke-width="1.75"
            />
            <component
              v-else-if="e.platform"
              :is="platformMeta[e.platform].icon"
              :size="14"
              :stroke-width="1.5"
            />
          </div>
          <span class="ui-item__url" :title="e.raw">{{ e.url ?? e.raw }}</span>
          <span v-if="e.message" class="ui-item__msg">{{ e.message }}</span>
        </li>
      </ul>
    </form>

    <template #footer>
      <div class="ui-foot-spacer" />
      <button
        type="button"
        class="btn-secondary"
        :disabled="submitting"
        @click="emit('close')"
      >
        {{ summary && summary.failed === 0 ? '关闭' : '取消' }}
      </button>
      <button
        type="button"
        class="btn-primary ui-submit"
        :disabled="submitting || validCount === 0 || !libraryId"
        @click="onSubmit"
      >
        <Loader2 v-if="submitting" :size="14" :stroke-width="2" class="ui-spin" />
        <Download v-else :size="14" :stroke-width="1.75" />
        {{ submitting ? '正在导入…' : `开始导入 (${validCount})` }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.ui-body {
  display: grid;
  gap: var(--s-4);
}

.ui-desc {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text-2);
  line-height: 1.6;
}

.ui-ta {
  width: 100%;
  min-height: 128px;
  padding: var(--s-3) var(--s-4);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text);
  font-family: var(--font-mono);
  font-size: var(--fs-13);
  line-height: 1.6;
  resize: vertical;
  outline: none;
  transition: all var(--dur-fast) var(--ease-default);
}
.ui-ta::placeholder {
  color: var(--c-text-3);
  font-family: var(--font-mono);
}
.ui-ta:hover:not(:disabled) {
  border-color: var(--c-border-2);
}
.ui-ta:focus {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}
.ui-ta:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* ---------- 两列:保存到文件夹 / AI 分析 ---------- */
.ui-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--s-4);
}

.ui-ai {
  display: grid;
  gap: var(--s-1);
}
.ui-ai__label {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  font-weight: 500;
}
.ui-ai__card {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  height: 40px;
  padding: 0 var(--s-3);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  background: var(--c-surface-2);
  color: var(--c-text-3);
  font-size: var(--fs-12);
  cursor: not-allowed;
  min-width: 0;
}
.ui-ai__icon { color: var(--c-text-3); flex-shrink: 0; }
.ui-ai__card > span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------- 汇总栏(绿色成功 / 红色失败)---------- */
.ui-summary {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  line-height: 1.5;
  border: 1px solid transparent;
}
.ui-summary--ok {
  background: var(--c-success-bg);
  color: var(--c-success);
  border-color: color-mix(in srgb, var(--c-success) 30%, transparent);
}
.ui-summary--bad {
  background: var(--c-danger-bg);
  color: var(--c-danger);
  border-color: color-mix(in srgb, var(--c-danger) 30%, transparent);
}
.ui-summary strong { font-weight: 600; }

/* ---------- 实时进度列表(提交中/完成后)---------- */
.ui-list {
  list-style: none;
  margin: 0;
  padding: var(--s-2);
  display: grid;
  gap: var(--s-1);
  max-height: 240px;
  overflow-y: auto;
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface-2);
}

.ui-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  font-size: var(--fs-12);
}
.ui-item--submitting { background: var(--c-primary-bg); }
.ui-item--success    { background: var(--c-success-bg); }
.ui-item--failed,
.ui-item--invalid    { background: var(--c-danger-bg); }

.ui-item__icon {
  flex-shrink: 0;
  display: inline-flex;
  color: var(--c-text-2);
}
.ui-item--submitting .ui-item__icon { color: var(--c-primary); }
.ui-item--success    .ui-item__icon { color: var(--c-success); }
.ui-item--failed     .ui-item__icon,
.ui-item--invalid    .ui-item__icon { color: var(--c-danger); }

.ui-item__url {
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex: 1;
  min-width: 0;
}
.ui-item__msg {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  white-space: nowrap;
  flex-shrink: 0;
}
.ui-item--failed .ui-item__msg,
.ui-item--invalid .ui-item__msg { color: var(--c-danger); }
.ui-item--success .ui-item__msg { color: var(--c-success); }

.ui-spin { animation: ui-spin 0.8s linear infinite; }
.ui-pop  { animation: dlg-pop-in 0.35s var(--ease-default); }
@keyframes ui-spin { to { transform: rotate(360deg); } }

/* ---------- Footer ---------- */
.ui-foot-spacer { flex: 1; }

.ui-submit {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
</style>
