<script setup lang="ts">
/**
 * SubmitReviewDialog · TASK-M2-010
 * 提交审核对话框(修订 7):紧急度 + 审核人 + 附言
 * 兼容 script 和 final 两种 target
 * 契约:review.http §1(script) / finals.http §6(final)
 */
import { ref, computed, watch } from 'vue'
import { useQuery, useMutation } from '@tanstack/vue-query'
import { Loader2 } from 'lucide-vue-next'

import AppDialog from '@/components/primitives/AppDialog.vue'
import AppSelect from '@/components/primitives/AppSelect.vue'
import AppTextarea from '@/components/primitives/AppTextarea.vue'
import { listTeamMembers } from '@/api/team'
import type { TeamMemberDTO } from '@/types/team'
import { submitScriptReview } from '@/api/script'
import { submitFinalReview } from '@/api/finals'
import type { SubmitReviewRequest, SubmitReviewResponseDTO } from '@/types/script'
import type { SubmitFinalReviewResponseDTO } from '@/api/finals'

type Urgency = 'low' | 'normal' | 'high'

interface Props {
  open: boolean
  /** 'script' | 'final' */
  targetType: 'script' | 'final'
  /** 数字主键 */
  targetId: number
  /** 展示名称(脚本标题 / 成片标题) */
  targetName: string
  /** 创作者 userId，在审核人列表中排除 */
  creatorId?: number | null
}

const props = defineProps<Props>()

const emit = defineEmits<{
  'update:open': [v: boolean]
  success: [data: unknown]
}>()

// ── Form state ──────────────────────────────────────────────────────────────
const urgency    = ref<Urgency>('normal')
const reviewerId = ref<number | null>(null)
const note       = ref('')

// 每次打开时重置表单
watch(
  () => props.open,
  (v) => {
    if (v) {
      urgency.value    = 'normal'
      reviewerId.value = null
      note.value       = ''
    }
  },
)

// ── 团队成员(审核人选项) ─────────────────────────────────────────────────────
const membersQuery = useQuery({
  queryKey: ['team-members-all'],
  queryFn: () => listTeamMembers({ size: 100 }).then((r) => r.data.data),
  staleTime: 60_000,
})

const reviewerOptions = computed<{ label: string; value: number | null }[]>(() => {
  const items: TeamMemberDTO[] = membersQuery.data.value?.items ?? []
  const excluded = props.creatorId ?? null
  return [
    { label: '暂不分配', value: null },
    ...items
      .filter((m) => m.userId !== excluded)
      .map((m) => ({ label: `${m.displayName}（${m.roleLabel}）`, value: m.userId })),
  ]
})

// ── Submit mutation ──────────────────────────────────────────────────────────
const submitError = ref<string | null>(null)

type SubmitResult = SubmitReviewResponseDTO | SubmitFinalReviewResponseDTO

const { mutate: doSubmit, isPending: isSubmitting } = useMutation<SubmitResult, unknown, void>({
  mutationFn: (): Promise<SubmitResult> => {
    const payload: SubmitReviewRequest = {
      urgency: urgency.value,
      ...(reviewerId.value != null ? { reviewerId: reviewerId.value } : {}),
      ...(note.value.trim() ? { note: note.value.trim() } : {}),
    }
    if (props.targetType === 'script') {
      return submitScriptReview(props.targetId, payload).then((r) => r.data.data)
    } else {
      return submitFinalReview(props.targetId, payload).then((r) => r.data.data)
    }
  },
  onSuccess: (data) => {
    submitError.value = null
    emit('success', data)
    emit('update:open', false)
  },
  onError: (err: unknown) => {
    const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
    submitError.value = msg ?? '提交失败，请稍后重试'
  },
})

function close() {
  if (isSubmitting.value) return
  emit('update:open', false)
}

const urgencyItems: { value: Urgency; label: string; emoji: string; cls: string }[] = [
  { value: 'high',   label: '加急',  emoji: '🔴', cls: 'urgency-high' },
  { value: 'normal', label: '正常',  emoji: '🟡', cls: 'urgency-normal' },
  { value: 'low',    label: '不急',  emoji: '🟢', cls: 'urgency-low' },
]

const noteLength = computed(() => note.value.length)
</script>

<template>
  <AppDialog
    :open="props.open"
    title="提交审核"
    size="md"
    :closable="!isSubmitting"
    @update:open="close"
  >
    <div class="srd-body">
      <!-- 目标名称 -->
      <p class="srd-target-name">
        {{ props.targetType === 'script' ? '脚本' : '成片' }}：<strong>{{ props.targetName }}</strong>
      </p>

      <!-- 紧急度(修订 7,必选) -->
      <div class="srd-field">
        <span class="srd-label">紧急度 <span class="srd-required">*</span></span>
        <div class="srd-urgency-group">
          <button
            v-for="item in urgencyItems"
            :key="item.value"
            type="button"
            class="srd-urgency-btn"
            :class="[item.cls, { 'srd-urgency-btn--active': urgency === item.value }]"
            @click="urgency = item.value"
          >
            <span class="srd-urgency-emoji">{{ item.emoji }}</span>
            {{ item.label }}
          </button>
        </div>
      </div>

      <!-- 审核人(可选) -->
      <div class="srd-field">
        <span class="srd-label">指定审核人</span>
        <AppSelect
          v-model="reviewerId"
          :options="reviewerOptions"
          placeholder="暂不分配，稍后分派"
          :disabled="membersQuery.isLoading.value"
        />
        <span v-if="membersQuery.isLoading.value" class="srd-hint">加载成员列表中…</span>
      </div>

      <!-- 附言(可选) -->
      <div class="srd-field">
        <span class="srd-label">附言 <span class="srd-char-count">{{ noteLength }}/500</span></span>
        <AppTextarea
          v-model="note"
          placeholder="请重点关注…（可选）"
          :rows="3"
          :maxlength="500"
          resize="none"
        />
      </div>

      <!-- 错误提示 -->
      <p v-if="submitError" class="srd-error">{{ submitError }}</p>
    </div>

    <template #footer>
      <button class="btn-secondary" :disabled="isSubmitting" @click="close">取消</button>
      <button class="btn-primary srd-submit-btn" :disabled="isSubmitting" @click="doSubmit()">
        <Loader2 v-if="isSubmitting" :size="14" :stroke-width="1.5" class="srd-spin" />
        {{ isSubmitting ? '提交中…' : '确认提交' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.srd-body {
  display: flex;
  flex-direction: column;
  gap: var(--s-5);
}

.srd-target-name {
  font-size: var(--fs-14);
  color: var(--c-text-2);
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  line-height: 1.5;
}

.srd-target-name strong {
  color: var(--c-text);
  font-weight: 600;
}

/* ── 字段布局 ── */
.srd-field {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.srd-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
  display: flex;
  align-items: center;
  gap: var(--s-1);
}

.srd-required {
  color: var(--c-danger);
}

.srd-char-count {
  margin-left: auto;
  font-weight: 400;
  color: var(--c-text-3);
}

.srd-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

/* ── 紧急度选择 ── */
.srd-urgency-group {
  display: flex;
  gap: var(--s-2);
}

.srd-urgency-btn {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-1);
  padding: var(--s-3) var(--s-4);
  border-radius: var(--r-md);
  border: 1.5px solid var(--c-border-2);
  background: var(--c-surface);
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text-2);
  cursor: pointer;
  transition: all 0.15s;
}

.srd-urgency-btn:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}

/* 加急 */
.srd-urgency-btn.urgency-high.srd-urgency-btn--active {
  border-color: var(--c-danger);
  background: rgba(217, 59, 48, 0.06);
  color: var(--c-danger);
}
/* 正常 */
.srd-urgency-btn.urgency-normal.srd-urgency-btn--active {
  border-color: var(--c-warning);
  background: rgba(232, 146, 0, 0.06);
  color: var(--c-warning);
}
/* 不急 */
.srd-urgency-btn.urgency-low.srd-urgency-btn--active {
  border-color: var(--c-success);
  background: rgba(47, 169, 90, 0.06);
  color: var(--c-success);
}

.srd-urgency-emoji {
  font-size: 14px;
  line-height: 1;
}

/* ── 错误 / 加载 ── */
.srd-error {
  font-size: var(--fs-13);
  color: var(--c-danger);
  padding: var(--s-2) var(--s-3);
  background: rgba(217, 59, 48, 0.06);
  border-radius: var(--r-sm);
}

/* ── 提交按钮 spinner ── */
.srd-submit-btn {
  display: flex;
  align-items: center;
  gap: var(--s-1);
}

.srd-spin {
  animation: srd-rotate 0.8s linear infinite;
}

@keyframes srd-rotate {
  to { transform: rotate(360deg); }
}
</style>
