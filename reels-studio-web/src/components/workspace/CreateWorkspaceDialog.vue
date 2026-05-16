<script setup lang="ts">
import { reactive, ref } from 'vue'
import { Loader2 } from 'lucide-vue-next'
import { AppDialog, AppInput, AppTextarea } from '@/components/primitives'
import { createWorkspace } from '@/api/workspace'

interface Props {
  open: boolean
}

defineProps<Props>()
const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
  (e: 'created'): void
}>()

const form = reactive({ name: '', description: '', type: 'team' as 'team' | 'personal' })
const submitting = ref(false)
const errorMsg = ref('')

function reset() {
  form.name = ''
  form.description = ''
  form.type = 'team'
  errorMsg.value = ''
}

function onClose() {
  if (submitting.value) return
  reset()
  emit('update:open', false)
}

async function onSubmit() {
  errorMsg.value = ''
  if (!form.name.trim()) {
    errorMsg.value = '工作区名称不能为空'
    return
  }
  submitting.value = true
  try {
    await createWorkspace({ name: form.name.trim(), description: form.description || undefined, type: form.type })
    reset()
    emit('update:open', false)
    emit('created')
  } catch (e: unknown) {
    const code = (e as { code?: number }).code
    if (code === 400029) {
      errorMsg.value = '同组织下已存在同名工作区'
    } else {
      errorMsg.value = (e instanceof Error ? e.message : '创建失败，请稍后重试')
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppDialog
    :open="open"
    title="创建工作区"
    size="sm"
    @update:open="onClose"
  >
    <div class="cwd">
      <div class="cwd-field">
        <label class="cwd-label">名称 <span class="cwd-required">*</span></label>
        <AppInput
          v-model="form.name"
          size="md"
          placeholder="输入工作区名称"
          :disabled="submitting"
          @keydown.enter="onSubmit"
        />
      </div>

      <div class="cwd-field">
        <label class="cwd-label">描述</label>
        <AppTextarea
          v-model="form.description"
          :rows="2"
          placeholder="可选，简要说明工作区用途"
          :disabled="submitting"
        />
      </div>

      <div class="cwd-field">
        <label class="cwd-label">类型</label>
        <div class="cwd-radio-group">
          <label class="cwd-radio" :class="{ 'cwd-radio-active': form.type === 'team' }">
            <input v-model="form.type" type="radio" value="team" :disabled="submitting" />
            团队工作区
          </label>
          <label class="cwd-radio" :class="{ 'cwd-radio-active': form.type === 'personal' }">
            <input v-model="form.type" type="radio" value="personal" :disabled="submitting" />
            个人工作区
          </label>
        </div>
      </div>

      <p v-if="errorMsg" class="cwd-error">{{ errorMsg }}</p>

      <div class="cwd-actions">
        <button
          type="button"
          class="btn-secondary btn-md"
          :disabled="submitting"
          @click="onClose"
        >
          取消
        </button>
        <button
          type="button"
          class="btn-primary btn-md"
          :disabled="submitting"
          @click="onSubmit"
        >
          <Loader2 v-if="submitting" :size="14" :stroke-width="1.5" class="cwd-spin" />
          {{ submitting ? '创建中…' : '创建' }}
        </button>
      </div>
    </div>
  </AppDialog>
</template>

<style scoped>
.cwd {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  padding: var(--s-1) 0 var(--s-2);
}

.cwd-field {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.cwd-label {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text-2);
}

.cwd-required {
  color: var(--c-danger);
}

.cwd-radio-group {
  display: flex;
  gap: var(--s-3);
}

.cwd-radio {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-13);
  color: var(--c-text);
  cursor: pointer;
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  transition: border-color 0.15s, background 0.15s;
}

.cwd-radio input[type='radio'] {
  accent-color: var(--c-primary);
  cursor: pointer;
}

.cwd-radio-active {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.cwd-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  margin: 0;
}

.cwd-actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--s-2);
  padding-top: var(--s-2);
}

.cwd-spin {
  animation: cwd-spin 0.8s linear infinite;
}

@keyframes cwd-spin {
  to { transform: rotate(360deg); }
}
</style>
