<script setup lang="ts">
/**
 * CreateScriptDialog · 新建脚本弹窗（从 ScriptPage.vue 抽出，视觉对齐 M3 规范）
 * 契约：POST /v1/scripts 或 /v1/scripts/from-template
 * 提交成功后 emit('created', scriptId)，由调用方负责跳转和缓存失效。
 */
import { ref, watch, computed } from 'vue'
import {
  PenLine as IconPenLine,
  FileText as IconFileText,
  Mic as IconMic,
  MapPin as IconMapPin,
  Star as IconStar,
  Loader2 as IconLoader,
} from 'lucide-vue-next'
import AppDialog from '@/components/primitives/AppDialog.vue'
import AppInput from '@/components/primitives/AppInput.vue'
import { createScript, createScriptFromTemplate } from '@/api/script'
import {
  type ScriptTemplateKey,
  TEMPLATE_LABELS,
  TEMPLATE_DESCRIPTIONS,
} from '@/types/script'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{
  'update:open': [v: boolean]
  created: [scriptId: number]
}>()

// UX-07：与 ScriptPage 共用同一 localStorage key
const LAST_CATEGORY_KEY = 'script-last-category'

const title      = ref('')
const category   = ref('')
const mode       = ref<'blank' | ScriptTemplateKey>('blank')
const submitting = ref(false)
const errorMsg   = ref('')

const canSubmit = computed(() => title.value.trim().length > 0 && !submitting.value)

// 每个模板对应的 Lucide 图标组件
const TEMPLATE_ICONS = {
  koubo_3shot:   IconMic,
  tandian_5shot: IconMapPin,
  ceping_4shot:  IconStar,
} satisfies Record<ScriptTemplateKey, unknown>

const TEMPLATE_KEYS = ['koubo_3shot', 'tandian_5shot', 'ceping_4shot'] as const satisfies readonly ScriptTemplateKey[]

// 打开时重置（category 保留 localStorage 值）
watch(() => props.open, (v) => {
  if (v) {
    title.value    = ''
    category.value = localStorage.getItem(LAST_CATEGORY_KEY) ?? ''
    mode.value     = 'blank'
    errorMsg.value = ''
  }
})

async function onSubmit() {
  if (!canSubmit.value) return
  errorMsg.value = ''
  submitting.value = true
  try {
    let scriptId: number
    if (mode.value === 'blank') {
      const res = await createScript({
        title: title.value.trim(),
        category: category.value.trim() || undefined,
      })
      scriptId = res.data.data.id
    } else {
      const res = await createScriptFromTemplate({
        templateKey: mode.value,
        title: title.value.trim(),
        category: category.value.trim() || undefined,
      })
      scriptId = res.data.data.id
    }
    if (category.value.trim()) {
      localStorage.setItem(LAST_CATEGORY_KEY, category.value.trim())
    }
    emit('update:open', false)
    emit('created', scriptId)
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    errorMsg.value = msg ?? '创建失败，请重试'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppDialog
    :open="props.open"
    title="新建脚本"
    size="md"
    :closable="!submitting"
    @update:open="(v) => { if (!v && !submitting) emit('update:open', false) }"
  >
    <div class="csd-wrap">
      <!-- ── Hero Banner ── -->
      <div class="csd-hero">
        <div class="csd-hero-icon">
          <IconPenLine :size="20" :stroke-width="1.5" />
        </div>
        <div class="csd-hero-text">
          从模板快速起步，或从空白开始自由创作
        </div>
      </div>

      <!-- ── 脚本标题 ── -->
      <div class="csd-field">
        <label class="csd-label">脚本标题 <em class="csd-req">*</em></label>
        <AppInput
          v-model="title"
          placeholder="例：种植牙科普系列 01"
          size="sm"
          :maxlength="500"
          autofocus
          @keydown.enter="onSubmit"
        />
      </div>

      <!-- ── 分类（可选）── -->
      <div class="csd-field">
        <label class="csd-label">分类（可选）</label>
        <AppInput
          v-model="category"
          placeholder="例：口播、探店、测评…"
          size="sm"
          :maxlength="100"
        />
      </div>

      <!-- ── 起步方式 ── -->
      <div class="csd-field">
        <label class="csd-label">起步方式</label>
        <div class="csd-templates">
          <!-- 空白脚本 -->
          <button
            type="button"
            class="csd-tpl-card"
            :class="{ 'is-active': mode === 'blank' }"
            @click="mode = 'blank'"
          >
            <div class="csd-tpl-icon">
              <IconFileText :size="16" :stroke-width="1.5" />
            </div>
            <div class="csd-tpl-title">空白脚本</div>
            <div class="csd-tpl-desc">完全自由，从零开始</div>
          </button>

          <!-- 内置模板 -->
          <button
            v-for="key in TEMPLATE_KEYS"
            :key="key"
            type="button"
            class="csd-tpl-card"
            :class="{ 'is-active': mode === key }"
            @click="mode = key"
          >
            <div class="csd-tpl-icon">
              <component :is="TEMPLATE_ICONS[key]" :size="16" :stroke-width="1.5" />
            </div>
            <div class="csd-tpl-title">{{ TEMPLATE_LABELS[key] }}</div>
            <div class="csd-tpl-desc">{{ TEMPLATE_DESCRIPTIONS[key] }}</div>
          </button>
        </div>
      </div>

      <div v-if="errorMsg" class="csd-error">{{ errorMsg }}</div>
    </div>

    <template #footer>
      <button
        type="button"
        class="btn-secondary"
        :disabled="submitting"
        @click="emit('update:open', false)"
      >
        取消
      </button>
      <button
        type="button"
        class="btn-primary"
        :disabled="!canSubmit"
        @click="onSubmit"
      >
        <IconLoader v-if="submitting" :size="13" :stroke-width="1.5" class="csd-spin" />
        <IconPenLine v-else :size="13" :stroke-width="1.5" />
        {{ submitting ? '创建中…' : '创建并进入编辑器' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.csd-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  min-width: 400px;
}

/* ── Hero Banner ── */
.csd-hero {
  --csd-hero-fg: #fff;
  --csd-hero-icon-bg: rgba(255, 255, 255, 0.18);
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
  padding: var(--s-3) var(--s-4);
  background: linear-gradient(135deg, var(--c-primary) 0%, var(--c-purple) 100%);
  border-radius: var(--r-md);
  margin: calc(var(--s-1) * -1) 0 0; /* compensates for AppDialog top content padding */
}

.csd-hero-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: var(--r-sm);
  background: var(--csd-hero-icon-bg);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--csd-hero-fg);
}

.csd-hero-text {
  font-size: var(--fs-12);
  color: color-mix(in srgb, var(--csd-hero-fg) 90%, transparent);
  line-height: 1.55;
  padding-top: calc(var(--s-1) + 2px); /* optical alignment with icon center */
}

/* ── 表单字段 ── */
.csd-field {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}

.csd-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
}

.csd-req {
  color: var(--c-danger);
  font-style: normal;
  margin-left: 2px;
}

/* ── 模板卡片网格 ── */
.csd-templates {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--s-2);
}

.csd-tpl-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--s-1);
  padding: var(--s-3);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  cursor: pointer;
  text-align: left;
  transition: border-color var(--dur-fast), background var(--dur-fast);
}

.csd-tpl-card:not(.is-active):hover {
  border-color: var(--c-border-2);
  background: var(--c-surface);
}

.csd-tpl-card.is-active {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
}

.csd-tpl-icon {
  color: var(--c-text-2);
}

.csd-tpl-card.is-active .csd-tpl-icon {
  color: var(--c-primary);
}

.csd-tpl-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}

.csd-tpl-desc {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  line-height: 1.4;
}

/* ── 错误 ── */
.csd-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  padding: var(--s-2) var(--s-3);
  background: color-mix(in srgb, var(--c-danger) 8%, transparent);
  border-radius: var(--r-sm);
}

/* ── loading 旋转 ── */
.csd-spin {
  animation: csd-spin 0.8s linear infinite;
}
@keyframes csd-spin { to { transform: rotate(360deg); } }
</style>
