<script setup lang="ts">
/**
 * 个人信息 · 查看账号 + 自助修改密码
 *
 * 密码忘记场景走管理员重置,不提供邮件/短信验证码流程。
 * 邮箱修改需走管理员在「团队管理」页操作。
 */
import { computed, ref } from 'vue'
import { Mail, Lock } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { AppInput } from '@/components/primitives'
import { changePassword } from '@/api/auth'
import { useToast } from '@/composables/useToast'

const auth = useAuthStore()
const toast = useToast()

const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const submitting = ref(false)
const errorMsg = ref('')

const currentEmail = computed(() => auth.user?.email ?? '')

async function onChangePassword() {
  errorMsg.value = ''
  if (!currentPassword.value) {
    errorMsg.value = '请输入当前密码'
    return
  }
  if (newPassword.value.length < 8) {
    errorMsg.value = '新密码长度至少 8 位'
    return
  }
  if (newPassword.value !== confirmPassword.value) {
    errorMsg.value = '两次输入的新密码不一致'
    return
  }
  if (newPassword.value === currentPassword.value) {
    errorMsg.value = '新密码不能与当前密码相同'
    return
  }

  submitting.value = true
  try {
    await changePassword({
      currentPassword: currentPassword.value,
      newPassword: newPassword.value,
    })
    toast.success('密码修改成功', '下次登录请使用新密码')
    currentPassword.value = ''
    newPassword.value = ''
    confirmPassword.value = ''
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '修改失败,请检查当前密码'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="pp">
    <header class="pp-head">
      <h2 class="pp-title">个人信息</h2>
      <p class="pp-sub">查看账号信息 · 修改登录密码</p>
    </header>

    <!-- 当前账号卡 -->
    <section class="pp-card">
      <div class="pp-card-head">
        <h3 class="pp-card-title">账号信息</h3>
      </div>
      <div class="pp-info">
        <div class="pp-info-row">
          <span class="pp-info-label">显示名称</span>
          <span class="pp-info-value">{{ auth.user?.displayName ?? '—' }}</span>
        </div>
        <div class="pp-info-row">
          <span class="pp-info-label">登录邮箱</span>
          <span class="pp-info-value pp-info-email">
            <Mail :size="14" :stroke-width="1.5" />
            {{ currentEmail || '—' }}
          </span>
        </div>
        <div class="pp-info-row">
          <span class="pp-info-label"></span>
          <span class="pp-info-hint">如需修改邮箱,请联系工作区管理员</span>
        </div>
      </div>
    </section>

    <!-- 修改密码卡 -->
    <section class="pp-card">
      <div class="pp-card-head">
        <h3 class="pp-card-title">修改密码</h3>
        <p class="pp-card-desc">
          需要验证当前密码。若已遗忘当前密码,请联系工作区管理员重置。
        </p>
      </div>

      <form class="pp-form" @submit.prevent="onChangePassword">
        <AppInput
          v-model="currentPassword"
          type="password"
          size="md"
          placeholder="当前密码"
          autocomplete="current-password"
          required
        >
          <template #leading>
            <Lock :size="16" :stroke-width="1.5" />
          </template>
        </AppInput>

        <AppInput
          v-model="newPassword"
          type="password"
          size="md"
          placeholder="新密码(至少 8 位)"
          autocomplete="new-password"
          required
        >
          <template #leading>
            <Lock :size="16" :stroke-width="1.5" />
          </template>
        </AppInput>

        <AppInput
          v-model="confirmPassword"
          type="password"
          size="md"
          placeholder="再次输入新密码"
          autocomplete="new-password"
          required
        >
          <template #leading>
            <Lock :size="16" :stroke-width="1.5" />
          </template>
        </AppInput>

        <p v-if="errorMsg" class="pp-error">{{ errorMsg }}</p>

        <div class="pp-actions">
          <button type="submit" :disabled="submitting" class="btn-primary btn-md">
            {{ submitting ? '提交中…' : '确认修改' }}
          </button>
        </div>
      </form>
    </section>
  </div>
</template>

<style scoped>
.pp {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  padding: var(--s-2);
}

.pp-head {
  padding: 0 var(--s-2);
}

.pp-title {
  font-size: var(--fs-20);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.015em;
}

.pp-sub {
  font-size: var(--fs-13);
  color: var(--c-text-3);
  margin-top: 2px;
}

.pp-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: var(--s-5) var(--s-6);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.pp-card-head {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
  border-bottom: 1px solid var(--c-border-soft);
  padding-bottom: var(--s-3);
}

.pp-card-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
}

.pp-card-desc {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.6;
}

.pp-info {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.pp-info-row {
  display: flex;
  align-items: center;
  gap: var(--s-4);
}

.pp-info-label {
  width: 88px;
  font-size: var(--fs-13);
  color: var(--c-text-3);
  flex-shrink: 0;
}

.pp-info-value {
  font-size: var(--fs-13);
  color: var(--c-text);
  font-weight: 500;
}

.pp-info-email {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  color: var(--c-text);
}

.pp-info-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-style: italic;
}

.pp-form {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  max-width: 420px;
}

.pp-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-danger);
}

.pp-actions {
  display: flex;
  gap: var(--s-2);
  justify-content: flex-end;
}
</style>
