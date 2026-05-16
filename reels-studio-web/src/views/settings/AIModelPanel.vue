<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient } from '@tanstack/vue-query'
import {
  Save,
  RotateCcw,
  Loader2,
  ShieldAlert,
  Sparkles,
  Mic,
  Eye,
  FileText,
  Link2,
  CheckCircle2,
  AlertCircle,
  Lock,
  KeyRound,
} from 'lucide-vue-next'
import {
  getAiModelSettings,
  updateAiModelSettings,
  testSpeechEngine,
  testVisionEngine,
  testTextEngine,
  testYunwuConnectivity,
} from '@/api/settings'
import type {
  AiModelSettings,
  UpdateAiModelSettingsPayload,
} from '@/types/settings'
import { AppInput } from '@/components/primitives'
import { useRole } from '@/composables/useRole'

const router = useRouter()
const { isSuperAdmin } = useRole()

// ===== 数据拉取 =====
const query = useQuery({
  queryKey: ['settings-ai-model'],
  queryFn: async () => {
    const res = await getAiModelSettings()
    return res.data.data
  },
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
})

const errorMessage = computed(() => {
  if (!query.isError.value) return null
  const err = query.error.value as { code?: number; message?: string } | null
  const code = err?.code ?? 0
  const map: Record<number, string> = {
    401002: '登录已过期，请重新登录',
    403003: '未选择工作区，请先切换工作区',
  }
  return map[code] ?? err?.message ?? '加载 AI 模型设置失败'
})

function goBack() {
  router.push('/dashboard')
}

// ===== 编辑态 =====
interface EditableFields {
  secretId: string
  secretKey: string
  visionModel: string
  yunwuApiKey: string   // 空 = 不更新
  yunwuManualKeyEnabled: boolean
  textModel: string
}

const form = reactive<EditableFields>({
  secretId: '',
  secretKey: '',
  visionModel: '',
  yunwuApiKey: '',
  yunwuManualKeyEnabled: true,
  textModel: '',
})

function hydrateFromServer(s: AiModelSettings) {
  form.secretId = s.speech?.secretId ?? ''
  form.secretKey = s.speech?.secretKey ?? ''
  form.visionModel = s.vision?.defaultModel ?? 'qwen-vl-max-latest'
  form.yunwuApiKey = ''  // key 不回显，每次留空
  form.yunwuManualKeyEnabled = s.vision?.yunwuManualKeyEnabled ?? true
  form.textModel = s.text?.defaultModel ?? 'qwen-turbo'
}

watch(
  () => query.data.value,
  (next) => { if (next) hydrateFromServer(next) },
  { immediate: true },
)

const isDirty = computed(() => {
  const s = query.data.value
  if (!s) return false
  return (
    form.secretId !== (s.speech?.secretId ?? '') ||
    form.secretKey !== (s.speech?.secretKey ?? '') ||
    form.visionModel !== (s.vision?.defaultModel ?? '') ||
    form.yunwuApiKey.trim() !== '' ||
    form.yunwuManualKeyEnabled !== (s.vision?.yunwuManualKeyEnabled ?? true) ||
    form.textModel !== (s.text?.defaultModel ?? 'qwen-turbo')
  )
})

function resetForm() {
  if (query.data.value) hydrateFromServer(query.data.value)
}

// ===== 超管锁：点击输入区提示 =====
const showLockHint = ref(false)
let lockHintTimer: ReturnType<typeof setTimeout> | null = null

function onLockedClick() {
  if (isSuperAdmin.value) return
  showLockHint.value = true
  if (lockHintTimer) clearTimeout(lockHintTimer)
  lockHintTimer = setTimeout(() => { showLockHint.value = false }, 3000)
}

// ===== 保存 =====
const queryClient = useQueryClient()
const toast = ref<{ type: 'ok' | 'err'; msg: string } | null>(null)

const mutation = useMutation({
  mutationFn: (payload: UpdateAiModelSettingsPayload) => updateAiModelSettings(payload),
  onSuccess: (res) => {
    queryClient.setQueryData(['settings-ai-model'], res.data.data)
    queryClient.invalidateQueries({ queryKey: ['ai-parse-engines'] })
    toast.value = { type: 'ok', msg: '✓ 设置已保存' }
    setTimeout(() => (toast.value = null), 2500)
  },
  onError: (err) => {
    const code = (err as { code?: number }).code
    const map: Record<number, string> = {
      400001: '参数有误（模型名或字段缺失）',
      401002: '登录已过期，请重新登录',
      403003: '未选择工作区',
    }
    toast.value = {
      type: 'err',
      msg: map[code ?? 0] ?? (err instanceof Error ? err.message : '保存失败'),
    }
  },
})

function onSave() {
  if (!isSuperAdmin.value) { onLockedClick(); return }
  if (!form.visionModel.trim()) {
    toast.value = { type: 'err', msg: '视觉模型名不能为空' }
    return
  }
  mutation.mutate({
    speech: { secretId: form.secretId, secretKey: form.secretKey },
    vision: {
      defaultModel: form.visionModel.trim(),
      yunwuApiKey: form.yunwuApiKey.trim() || undefined,
      yunwuManualKeyEnabled: form.yunwuManualKeyEnabled,
    },
    text: { defaultModel: form.textModel.trim() || 'qwen-turbo' },
  })
}

// ===== 云雾连通测试 =====
const yunwuTest = reactive<TestState>({ status: 'idle', message: '' })

/** 把当前页面的云雾 Key/开关包装成请求体。Key 留空 = 让后端用 DB 保存值。 */
function yunwuOverrides() {
  const key = form.yunwuApiKey.trim()
  return {
    yunwuApiKey: key === '' ? undefined : key,
    yunwuManualKeyEnabled: form.yunwuManualKeyEnabled,
  }
}

async function onTestYunwu() {
  if (!isSuperAdmin.value) { onLockedClick(); return }
  yunwuTest.status = 'testing'
  yunwuTest.message = ''
  try {
    const res = await testYunwuConnectivity(yunwuOverrides())
    const data = res.data.data
    yunwuTest.status = data.ok ? 'ok' : 'err'
    yunwuTest.message = data.message
  } catch (err) {
    yunwuTest.status = 'err'
    yunwuTest.message = err instanceof Error ? err.message : '测试失败'
  }
}
// 切换开关或改 key 后,重置云雾测试状态(避免过期信息误导)
watch(() => [form.yunwuApiKey, form.yunwuManualKeyEnabled], () => {
  if (yunwuTest.status !== 'idle') { yunwuTest.status = 'idle'; yunwuTest.message = '' }
})

// ===== 语音测试 =====
interface TestState {
  status: 'idle' | 'testing' | 'ok' | 'err'
  message: string
}
const speechTest = reactive<TestState>({ status: 'idle', message: '' })
const visionTest = reactive<TestState>({ status: 'idle', message: '' })
const textTest = reactive<TestState>({ status: 'idle', message: '' })

async function onTestSpeech() {
  if (!isSuperAdmin.value) { onLockedClick(); return }
  if (!form.secretId || !form.secretKey) {
    speechTest.status = 'err'
    speechTest.message = 'SecretId / SecretKey 不能为空'
    return
  }
  speechTest.status = 'testing'
  speechTest.message = ''
  try {
    const res = await testSpeechEngine({ secretId: form.secretId, secretKey: form.secretKey })
    const data = res.data.data
    speechTest.status = data.ok ? 'ok' : 'err'
    speechTest.message = data.message
  } catch (err) {
    speechTest.status = 'err'
    speechTest.message = err instanceof Error ? err.message : '测试失败'
  }
}

watch(() => [form.secretId, form.secretKey], () => {
  if (speechTest.status !== 'idle') { speechTest.status = 'idle'; speechTest.message = '' }
})

// ===== 视觉测试 =====
async function onTestVision() {
  if (!isSuperAdmin.value) { onLockedClick(); return }
  const model = form.visionModel.trim()
  if (!model) {
    visionTest.status = 'err'
    visionTest.message = '请先填写模型名称'
    return
  }
  visionTest.status = 'testing'
  visionTest.message = ''
  try {
    const res = await testVisionEngine({ model, ...yunwuOverrides() })
    const data = res.data.data
    visionTest.status = data.ok ? 'ok' : 'err'
    visionTest.message = data.message
  } catch (err) {
    visionTest.status = 'err'
    visionTest.message = err instanceof Error ? err.message : '测试失败'
  }
}

// 视觉模型 + 共享的云雾 Key/开关任一变化 → 重置上次的测试结果,避免误导
watch(() => [form.visionModel, form.yunwuApiKey, form.yunwuManualKeyEnabled], () => {
  if (visionTest.status !== 'idle') { visionTest.status = 'idle'; visionTest.message = '' }
})

// ===== 文字模型测试 =====
async function onTestText() {
  if (!isSuperAdmin.value) { onLockedClick(); return }
  const model = form.textModel.trim()
  if (!model) {
    textTest.status = 'err'
    textTest.message = '请先填写模型名称'
    return
  }
  textTest.status = 'testing'
  textTest.message = ''
  try {
    const res = await testTextEngine({ model, ...yunwuOverrides() })
    const data = res.data.data
    textTest.status = data.ok ? 'ok' : 'err'
    textTest.message = data.message
  } catch (err) {
    textTest.status = 'err'
    textTest.message = err instanceof Error ? err.message : '测试失败'
  }
}

// 文字模型 + 共享的云雾 Key/开关任一变化 → 重置上次的测试结果
watch(() => [form.textModel, form.yunwuApiKey, form.yunwuManualKeyEnabled], () => {
  if (textTest.status !== 'idle') { textTest.status = 'idle'; textTest.message = '' }
})
</script>

<template>
  <div class="ai">
    <header class="ai-head">
      <div>
        <div class="ai-title">AI 模型配置</div>
        <div class="ai-sub">语音识别 · 视觉理解 · 云雾统一中转</div>
      </div>
      <div v-if="query.data.value" class="ai-meta">
        <Sparkles :size="14" :stroke-width="1.5" />
        <span>当前视觉：{{ query.data.value.vision.defaultModel }}</span>
      </div>
    </header>

    <!-- 加载态 -->
    <div v-if="query.isLoading.value" class="ai-loading">
      <Loader2 :size="20" :stroke-width="1.5" class="ai-spin" />
      <span>加载中…</span>
    </div>

    <!-- 错误态 -->
    <div v-else-if="query.isError.value" class="ai-error-card">
      <ShieldAlert :size="40" :stroke-width="1.5" class="ai-error-icon" />
      <div class="ai-error-title">无法加载 AI 模型设置</div>
      <div class="ai-error-msg">{{ errorMessage }}</div>
      <button type="button" class="btn-secondary btn-md" @click="goBack">
        返回仪表盘
      </button>
    </div>

    <!-- 正常态 -->
    <template v-else-if="query.data.value">
      <!-- 超管锁定提示条 -->
      <div v-if="!isSuperAdmin" class="ai-lock-bar" @click="onLockedClick">
        <Lock :size="14" :stroke-width="1.5" />
        <span>当前以只读模式查看 · 仅系统超管可修改 AI 配置</span>
        <span v-if="showLockHint" class="ai-lock-hint">需要系统超管权限</span>
      </div>

      <!-- 语音识别 -->
      <section class="ai-card" :class="{ 'ai-card-readonly': !isSuperAdmin }">
        <div class="ai-card-title">
          <Mic :size="16" :stroke-width="1.5" />
          <span>语音识别引擎</span>
        </div>

        <div class="ai-engine-single">
          <div class="ai-engine-single-head">
            <div class="ai-engine-single-name">腾讯云 ASR</div>
            <span class="ai-badge">当前唯一引擎</span>
          </div>
          <div class="ai-engine-single-desc">
            中文识别准确 · 支持普通话与主流方言 · 计费约 ¥1.2 / 小时
          </div>
        </div>

        <div class="ai-input-group" @click.capture="!isSuperAdmin && onLockedClick()">
          <div class="ai-field">
            <label class="ai-field-label">SecretId</label>
            <AppInput
              v-model="form.secretId"
              placeholder="AKID..."
              size="md"
              autocomplete="off"
              :disabled="!isSuperAdmin"
            />
          </div>
          <div class="ai-field">
            <label class="ai-field-label">SecretKey</label>
            <AppInput
              v-model="form.secretKey"
              type="password"
              placeholder="输入腾讯云 SecretKey"
              size="md"
              autocomplete="new-password"
              :disabled="!isSuperAdmin"
            />
          </div>
        </div>

        <div class="ai-test-row">
          <button
            type="button"
            class="btn-secondary btn-sm"
            :disabled="speechTest.status === 'testing'"
            @click="onTestSpeech"
          >
            <Link2 :size="14" :stroke-width="1.5" />
            {{ speechTest.status === 'testing' ? '测试中…' : '测试连接' }}
          </button>
          <div v-if="speechTest.status === 'ok'" class="ai-test-result ai-test-ok">
            <CheckCircle2 :size="14" :stroke-width="1.5" />
            {{ speechTest.message }}
          </div>
          <div v-else-if="speechTest.status === 'err'" class="ai-test-result ai-test-err">
            <AlertCircle :size="14" :stroke-width="1.5" />
            {{ speechTest.message }}
          </div>
        </div>

        <div class="ai-hint">
          口播稿提取（P1）使用腾讯云 ASR，未配置密钥时将跳过语音转写环节。
        </div>
      </section>

      <!-- 云雾 API Key（全局中转网关，视觉/脚本模型共用） -->
      <section class="ai-card" :class="{ 'ai-card-readonly': !isSuperAdmin }">
        <div class="ai-card-title">
          <KeyRound :size="16" :stroke-width="1.5" />
          <span>云雾 API Key（全局中转网关）</span>
        </div>

        <div class="ai-vision-fields" @click.capture="!isSuperAdmin && onLockedClick()">
          <div class="ai-field">
            <label class="ai-field-label">
              API Key
              <span
                v-if="query.data.value.vision.yunwuApiKeyConfigured"
                class="ai-key-configured"
              >
                ✓ 已配置
              </span>
              <span v-else class="ai-key-missing">未配置</span>
            </label>
            <AppInput
              v-model="form.yunwuApiKey"
              type="password"
              :placeholder="query.data.value.vision.yunwuApiKeyConfigured
                ? (form.yunwuManualKeyEnabled ? '留空保留现有 Key,填写则覆盖' : '已关闭「启用手动 Key」,输入框禁用')
                : 'sk-... 填写云雾 API Key'"
              size="md"
              autocomplete="new-password"
              :disabled="!isSuperAdmin || !form.yunwuManualKeyEnabled"
            />

            <!-- 启用开关 + 实时连通测试 -->
            <div class="ai-toggle-row">
              <label class="ai-toggle" :class="{ 'is-disabled': !isSuperAdmin }">
                <input
                  v-model="form.yunwuManualKeyEnabled"
                  type="checkbox"
                  :disabled="!isSuperAdmin"
                />
                <span class="ai-toggle-track"><span class="ai-toggle-thumb" /></span>
                <span class="ai-toggle-label">
                  启用手动配置的 API Key
                  <span class="ai-toggle-hint">
                    {{ form.yunwuManualKeyEnabled
                        ? '生效:管理后台 Key 优先'
                        : '已关闭:回退到服务器 env 配置的 Key' }}
                  </span>
                </span>
              </label>

              <button
                type="button"
                class="btn-secondary btn-sm"
                :disabled="yunwuTest.status === 'testing'"
                @click="onTestYunwu"
              >
                <Link2 :size="14" :stroke-width="1.5" />
                {{ yunwuTest.status === 'testing' ? '测试中…' : '测试云雾连通' }}
              </button>
            </div>

            <div v-if="yunwuTest.status === 'ok'" class="ai-test-result ai-test-ok">
              <CheckCircle2 :size="14" :stroke-width="1.5" />
              {{ yunwuTest.message }}
            </div>
            <div v-else-if="yunwuTest.status === 'err'" class="ai-test-result ai-test-err">
              <AlertCircle :size="14" :stroke-width="1.5" />
              {{ yunwuTest.message }}
            </div>
          </div>
        </div>

        <div class="ai-hint">
          视觉理解与脚本生成统一走
          <code>{{ query.data.value.vision.yunwuBaseUrl }}</code>
          中转，Key 一处配置全局生效。点击「测试云雾连通」按当前输入值实时校验,无需先点保存。
        </div>
      </section>

      <!-- 视觉理解 -->
      <section class="ai-card" :class="{ 'ai-card-readonly': !isSuperAdmin }">
        <div class="ai-card-title">
          <Eye :size="16" :stroke-width="1.5" />
          <span>视觉理解引擎</span>
        </div>

        <div class="ai-vision-fields" @click.capture="!isSuperAdmin && onLockedClick()">
          <div class="ai-field">
            <label class="ai-field-label">视觉模型名称</label>
            <AppInput
              v-model="form.visionModel"
              placeholder="qwen-vl-max-latest"
              size="md"
              autocomplete="off"
              :disabled="!isSuperAdmin"
            />
          </div>
        </div>

        <div class="ai-test-row">
          <button
            type="button"
            class="btn-secondary btn-sm"
            :disabled="visionTest.status === 'testing'"
            @click="onTestVision"
          >
            <Link2 :size="14" :stroke-width="1.5" />
            {{ visionTest.status === 'testing' ? '测试中…' : '测试视觉理解引擎连接' }}
          </button>
          <div v-if="visionTest.status === 'ok'" class="ai-test-result ai-test-ok">
            <CheckCircle2 :size="14" :stroke-width="1.5" />
            {{ visionTest.message }}
          </div>
          <div v-else-if="visionTest.status === 'err'" class="ai-test-result ai-test-err">
            <AlertCircle :size="14" :stroke-width="1.5" />
            {{ visionTest.message }}
          </div>
        </div>

        <div class="ai-hint">
          输入任意云雾支持的视觉模型名即可（如 <code>qwen-vl-max-latest</code>、<code>gpt-4o</code>、<code>claude-3-5-sonnet-20241022</code>）。
          AI 素材解析（P2）和爆款解析均使用此模型。点击测试按当前输入实时校验,无需先点保存。
        </div>
      </section>

      <!-- 脚本生成模型 -->
      <section class="ai-card" :class="{ 'ai-card-readonly': !isSuperAdmin }">
        <div class="ai-card-title">
          <FileText :size="16" :stroke-width="1.5" />
          <span>脚本生成模型（文字模型）</span>
        </div>

        <div class="ai-vision-fields" @click.capture="!isSuperAdmin && onLockedClick()">
          <div class="ai-field">
            <label class="ai-field-label">模型名称</label>
            <AppInput
              v-model="form.textModel"
              placeholder="qwen-max"
              size="md"
              autocomplete="off"
              :disabled="!isSuperAdmin"
            />
          </div>
        </div>

        <div class="ai-test-row">
          <button
            type="button"
            class="btn-secondary btn-sm"
            :disabled="textTest.status === 'testing'"
            @click="onTestText"
          >
            <Link2 :size="14" :stroke-width="1.5" />
            {{ textTest.status === 'testing' ? '测试中…' : '测试脚本生成模型连接' }}
          </button>
          <div v-if="textTest.status === 'ok'" class="ai-test-result ai-test-ok">
            <CheckCircle2 :size="14" :stroke-width="1.5" />
            {{ textTest.message }}
          </div>
          <div v-else-if="textTest.status === 'err'" class="ai-test-result ai-test-err">
            <AlertCircle :size="14" :stroke-width="1.5" />
            {{ textTest.message }}
          </div>
        </div>

        <div class="ai-hint">
          用于 AI 脚本生成（分镜草稿）。默认 <code>qwen-turbo</code>，输入任意云雾支持的文字模型名即可。
          API Key 与视觉引擎共用同一个云雾 Key。
        </div>
      </section>

      <!-- 动作条 -->
      <footer class="ai-actions">
        <div v-if="toast" class="ai-toast" :class="`ai-toast-${toast.type}`">
          {{ toast.msg }}
        </div>
        <div v-if="!isSuperAdmin" class="ai-readonly-hint">
          <Lock :size="12" :stroke-width="1.5" />
          <span>只读模式，联系系统超管修改配置</span>
        </div>
        <div class="ai-actions-right">
          <button
            type="button"
            class="btn-secondary btn-md"
            :disabled="!isDirty || mutation.isPending.value"
            @click="resetForm"
          >
            <RotateCcw :size="14" :stroke-width="1.5" />
            重置
          </button>
          <button
            type="button"
            class="btn-primary btn-md"
            :disabled="!isDirty || mutation.isPending.value || !isSuperAdmin"
            @click="onSave"
          >
            <Save :size="14" :stroke-width="1.5" />
            {{ mutation.isPending.value ? '保存中…' : '保存修改' }}
          </button>
        </div>
      </footer>
    </template>
  </div>
</template>

<style scoped>
.ai {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.ai-head {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-5) var(--s-6);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-4);
}

.ai-title {
  font-size: var(--fs-19);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.ai-sub {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: var(--s-1);
}

.ai-meta {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-12);
  color: var(--c-primary);
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  background: var(--c-primary-bg);
}

.ai-loading,
.ai-error-card {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-8);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.ai-spin {
  animation: ai-spin 0.8s linear infinite;
}

@keyframes ai-spin {
  to { transform: rotate(360deg); }
}

.ai-error-icon { color: var(--c-warning); }
.ai-error-title { font-size: var(--fs-17); font-weight: 600; color: var(--c-text); }
.ai-error-msg {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  max-width: 380px;
  text-align: center;
  line-height: 1.6;
}

/* 超管锁定提示条 */
.ai-lock-bar {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  background: color-mix(in srgb, var(--c-warning) 8%, transparent);
  border: 1px solid color-mix(in srgb, var(--c-warning) 30%, transparent);
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  color: var(--c-text-2);
  cursor: pointer;
  user-select: none;
}

.ai-lock-hint {
  margin-left: auto;
  color: var(--c-warning);
  font-weight: 600;
  animation: ai-hint-in 0.15s ease;
}

@keyframes ai-hint-in {
  from { opacity: 0; transform: translateX(4px); }
  to   { opacity: 1; transform: translateX(0); }
}

.ai-card {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-5) var(--s-6);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.ai-card-readonly {
  opacity: 0.85;
}

.ai-card-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  padding-bottom: var(--s-2);
  border-bottom: 1px solid var(--c-border);
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.ai-card-title::before {
  content: '';
  width: 3px;
  height: 14px;
  background: var(--c-primary);
  border-radius: 2px;
}

/* 语音固定卡片 */
.ai-engine-single {
  background: var(--c-primary-bg);
  border: 1.5px solid var(--c-primary);
  border-radius: var(--r-md);
  padding: var(--s-3) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}

.ai-engine-single-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-2);
}

.ai-engine-single-name {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-primary);
}

.ai-engine-single-desc {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.ai-badge {
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-11);
  font-weight: 600;
  padding: 2px var(--s-2);
  border-radius: var(--r-sm);
}

/* 输入区 */
.ai-input-group {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--s-3);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  padding: var(--s-4);
}

.ai-vision-fields {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  padding: var(--s-4);
}

.ai-field {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
  min-width: 0;
}

.ai-field-label {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-weight: 500;
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.ai-key-configured {
  font-size: var(--fs-11);
  color: var(--c-success);
  font-weight: 600;
}

.ai-key-missing {
  font-size: var(--fs-11);
  color: var(--c-warning);
  font-weight: 600;
}

.ai-test-row {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  flex-wrap: wrap;
}

.ai-test-result {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-12);
}

.ai-test-ok { color: var(--c-success); }
.ai-test-err { color: var(--c-danger); }

/* ===== 云雾 API Key 开关 ===== */
.ai-toggle-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  flex-wrap: wrap;
  margin-top: var(--s-2);
  padding: var(--s-2) var(--s-3);
  background: color-mix(in srgb, var(--c-text-3) 4%, transparent);
  border-radius: var(--r-sm);
}

.ai-toggle {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  cursor: pointer;
  user-select: none;
}

.ai-toggle.is-disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.ai-toggle input[type='checkbox'] {
  position: absolute;
  opacity: 0;
  pointer-events: none;
}

.ai-toggle-track {
  position: relative;
  display: inline-block;
  width: 32px;
  height: 18px;
  background: var(--c-border-2);
  border-radius: 999px;
  transition: background var(--dur-fast);
  flex-shrink: 0;
}

.ai-toggle input[type='checkbox']:checked + .ai-toggle-track {
  background: var(--c-primary);
}

.ai-toggle-thumb {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 14px;
  height: 14px;
  background: var(--c-surface);
  border-radius: 50%;
  transition: transform var(--dur-fast);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.15);
}

.ai-toggle input[type='checkbox']:checked + .ai-toggle-track > .ai-toggle-thumb {
  transform: translateX(14px);
}

.ai-toggle-label {
  display: inline-flex;
  flex-direction: column;
  gap: 2px;
  font-size: var(--fs-12);
  color: var(--c-text);
  font-weight: 500;
}

.ai-toggle-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 400;
}

.ai-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  line-height: 1.6;
}

.ai-hint code {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  padding: 0 4px;
  border-radius: 3px;
  background: var(--c-surface-2);
  color: var(--c-text-2);
}

/* 动作条 */
.ai-actions {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-4) var(--s-6);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-4);
  position: sticky;
  bottom: var(--s-4);
  z-index: 5;
}

.ai-actions-right {
  display: flex;
  gap: var(--s-2);
  margin-left: auto;
}

.ai-readonly-hint {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.ai-toast {
  font-size: var(--fs-12);
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
}

.ai-toast-ok {
  color: var(--c-success);
  background: color-mix(in srgb, var(--c-success) 10%, transparent);
}

.ai-toast-err {
  color: var(--c-danger);
  background: color-mix(in srgb, var(--c-danger) 10%, transparent);
}
</style>
