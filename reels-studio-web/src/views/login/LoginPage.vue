<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Mail, Lock } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import { AppInput } from '@/components/primitives'
import AppDialog from '@/components/primitives/AppDialog.vue'

const REMEMBERED_EMAIL_KEY = 'reels-remembered-email'

// 开发阶段默认填充超管账号,生产构建自动留空;若 localStorage 有记忆邮箱则优先用
const initialEmail =
  localStorage.getItem(REMEMBERED_EMAIL_KEY) ??
  (import.meta.env.DEV ? 'admin@reels.local' : '')

const email = ref(initialEmail)
const password = ref(import.meta.env.DEV && !localStorage.getItem(REMEMBERED_EMAIL_KEY) ? 'Admin@123456' : '')
const remember = ref(!!localStorage.getItem(REMEMBERED_EMAIL_KEY))
const loading = ref(false)
const errorMsg = ref('')
const showForgotDialog = ref(false)

const auth = useAuthStore()
const workspace = useWorkspaceStore()
const route = useRoute()
const router = useRouter()

onMounted(() => {
  // 如果 query 里带 email(比如管理员重置后跳回登录页),优先用
  const q = route.query.email
  if (typeof q === 'string' && q) email.value = q
})

async function onSubmit() {
  errorMsg.value = ''
  loading.value = true
  try {
    const redirectUri = (route.query.redirect_uri as string) || undefined
    const data = await auth.login({
      email: email.value,
      password: password.value,
      rememberMe: remember.value,
      redirectUri,
    })

    // 「记住我」:仅记住邮箱地址,不存密码(安全基线)
    if (remember.value) {
      localStorage.setItem(REMEMBERED_EMAIL_KEY, email.value)
    } else {
      localStorage.removeItem(REMEMBERED_EMAIL_KEY)
    }

    // D5: 登录成功后按后端返回的 redirectUri 回跳;若只有一个工作区则自动选中
    if (data.workspaces.length === 1) {
      // 关键:必须先 switch-workspace 换到 workspace-bound token,
      // 否则后续所有需要 workspace 上下文的 API(library / asset / folder)都会 403。
      // 见 handoff 2026-04-10-qa-to-fe-m1-009-missing-switch-workspace.md
      const only = data.workspaces[0]
      await auth.switchTo(only.id)
      workspace.select(only.id)
      router.push(data.redirectUri || '/dashboard')
    } else {
      router.push({ name: 'workspace-select', query: route.query })
    }
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '登录失败'
  } finally {
    loading.value = false
  }
}

function onForgotClick(e: Event) {
  e.preventDefault()
  showForgotDialog.value = true
}
</script>

<template>
  <div class="lg-shell">
    <div class="lg-card">
      <!-- 左侧:品牌渐变面板 -->
      <aside class="lg-brand">
        <div class="lg-brand-top">
          <h1 class="lg-brand-title">点金手内容岛</h1>
          <p class="lg-brand-tagline">全域素材智能打标</p>
          <p class="lg-brand-sub">
            短视频团队的智能工作台<br />
            素材 · 脚本 · 审核 一站式协作
          </p>
        </div>
        <div class="lg-brand-foot">v3.5 · 专业版</div>
      </aside>

      <!-- 右侧:表单面板 -->
      <section class="lg-form-wrap">
        <h2 class="lg-form-title">登录账号</h2>
        <p class="lg-form-subtitle">使用邮箱密码继续</p>

        <form class="lg-form" @submit.prevent="onSubmit">
          <AppInput
            v-model="email"
            type="email"
            size="lg"
            placeholder="邮箱地址"
            autocomplete="email"
            required
          >
            <template #leading>
              <Mail :size="16" :stroke-width="1.5" />
            </template>
          </AppInput>

          <AppInput
            v-model="password"
            type="password"
            size="lg"
            placeholder="密码"
            autocomplete="current-password"
            required
          >
            <template #leading>
              <Lock :size="16" :stroke-width="1.5" />
            </template>
          </AppInput>

          <div class="lg-row">
            <label class="lg-remember">
              <input v-model="remember" type="checkbox" />
              <span>记住我</span>
            </label>
            <a href="#" class="lg-link" @click="onForgotClick">忘记密码?</a>
          </div>

          <p v-if="errorMsg" class="lg-error">{{ errorMsg }}</p>

          <button type="submit" :disabled="loading" class="btn-primary btn-lg w-full">
            {{ loading ? '登录中…' : '登录' }}
          </button>
        </form>
      </section>
    </div>

    <AppDialog
      v-model:open="showForgotDialog"
      title="忘记密码?"
      description="请联系您的工作区管理员为您重置密码。"
      size="sm"
    >
      <div class="fp-dlg">
        <p class="fp-dlg-line">
          管理员路径:<strong>团队管理 → 选择成员 → 重置密码</strong>
        </p>
        <p class="fp-dlg-hint">
          重置完成后,您可使用管理员告知的新密码登录,并在「个人信息」页自助修改。
        </p>
      </div>
      <template #footer>
        <button type="button" class="btn-primary btn-md" @click="showForgotDialog = false">
          我知道了
        </button>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.lg-shell {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-bg);
  padding: var(--s-6);
}

.lg-card {
  width: 920px;
  max-width: 100%;
  min-height: 560px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-xl);
  box-shadow: var(--sh-3);
  overflow: hidden;
  display: grid;
  grid-template-columns: 1fr 1fr;
  animation: lg-rise 0.4s var(--ease-default);
}

@keyframes lg-rise {
  from { opacity: 0; transform: translateY(8px); }
  to   { opacity: 1; transform: translateY(0); }
}

/* ---------- 左侧品牌面板 ---------- */
.lg-brand {
  background: var(--grad-hero-gold);
  color: var(--c-ink-text);
  padding: var(--s-10) var(--s-8);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  position: relative;
  overflow: hidden;
}

.lg-brand::before {
  content: '';
  position: absolute;
  top: -30%;
  right: -20%;
  width: 70%;
  height: 160%;
  background: radial-gradient(circle, rgba(212, 175, 55, 0.35) 0%, transparent 65%);
  pointer-events: none;
}

.lg-brand-top {
  position: relative;
}

.lg-brand-title {
  font-size: var(--fs-34);
  font-weight: 600;
  letter-spacing: -0.03em;
  margin-bottom: var(--s-2);
  line-height: 1.1;
  background: var(--grad-gold-shine);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.lg-brand-tagline {
  font-size: var(--fs-13);
  font-weight: 500;
  letter-spacing: 0.12em;
  opacity: 0.65;
  margin-bottom: var(--s-4);
}

.lg-brand-sub {
  font-size: var(--fs-15);
  line-height: 1.7;
  opacity: 0.92;
  letter-spacing: -0.005em;
}

.lg-brand-foot {
  position: relative;
  font-size: var(--fs-12);
  opacity: 0.7;
  font-family: var(--font-mono);
  letter-spacing: 0.03em;
}

/* ---------- 右侧表单面板 ---------- */
.lg-form-wrap {
  padding: var(--s-10) var(--s-8);
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.lg-form-title {
  font-size: var(--fs-22);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.02em;
  margin-bottom: var(--s-2);
}

.lg-form-subtitle {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-bottom: var(--s-5);
}

.lg-form {
  display: grid;
  gap: var(--s-4);
}

.lg-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: var(--fs-13);
  margin-top: -2px;
}

.lg-remember {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-2);
  cursor: pointer;
  user-select: none;
}

.lg-remember input[type='checkbox'] {
  width: 14px;
  height: 14px;
  accent-color: var(--c-primary);
  cursor: pointer;
}

.lg-link {
  color: var(--c-primary);
  font-weight: 500;
  transition: color var(--dur-default);
  cursor: pointer;
}

.lg-link:hover {
  color: var(--c-primary-hover);
}

.lg-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-danger);
}

.fp-dlg {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  padding: var(--s-2) 0;
}

.fp-dlg-line {
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.6;
}

.fp-dlg-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.6;
}

/* ---------- 窄屏降级:合并为单栏 ---------- */
@media (max-width: 720px) {
  .lg-card {
    grid-template-columns: 1fr;
  }
  .lg-brand {
    padding: var(--s-6);
    min-height: 180px;
  }
  .lg-form-wrap {
    padding: var(--s-6);
  }
}
</style>
