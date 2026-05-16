<script setup lang="ts">
import { ref, watch } from 'vue'
import { X } from 'lucide-vue-next'
import type { LibraryAccessType, CreateLibraryPayload } from '@/types/library'
import { AppInput, AppTextarea, AppSelect } from '@/components/primitives'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{
  (e: 'close'): void
  (e: 'submit', payload: CreateLibraryPayload): void
}>()

const name = ref('')
const description = ref('')
const teamGroupId = ref<number | null>(null)
const accessType = ref<LibraryAccessType>('team')
const submitting = ref(false)
const errorMessage = ref<string | null>(null)

watch(
  () => props.open,
  (next) => {
    if (next) {
      name.value = ''
      description.value = ''
      teamGroupId.value = null
      accessType.value = 'team'
      errorMessage.value = null
      submitting.value = false
    }
  }
)

// 团队选项 · M1-Sprint4 起接入真实团队组 API,当前占位为"整个工作区"
const teamOptions = [
  {
    label: '整个工作区',
    value: null,
    description: '所有工作区成员均可访问',
  },
]

// 访问设置三态
const accessOptions: { label: string; value: LibraryAccessType; description: string }[] = [
  { label: '👥 团队可见', value: 'team',    description: '工作区成员可见' },
  { label: '🔒 小组可见', value: 'group',   description: '指定团队组可见' },
  { label: '🙈 仅自己',   value: 'private', description: '只有创建者可见' },
]

async function onSubmit() {
  errorMessage.value = null
  if (!name.value.trim()) {
    errorMessage.value = '请输入素材库名称'
    return
  }
  if (name.value.length > 200) {
    errorMessage.value = '名称不超过 200 字'
    return
  }
  try {
    submitting.value = true
    emit('submit', {
      name: name.value.trim(),
      description: description.value.trim() || undefined,
      teamGroupId: teamGroupId.value,
      accessType: accessType.value,
    })
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <Teleport to="body">
    <Transition name="dlg">
      <div v-if="props.open" class="dlg-backdrop" @click.self="emit('close')">
        <div class="dlg">
          <header class="dlg-head">
            <h3 class="dlg-title">新建素材库</h3>
            <button class="dlg-close" type="button" @click="emit('close')">
              <X :size="18" :stroke-width="1.5" />
            </button>
          </header>

          <form class="dlg-body" @submit.prevent="onSubmit">
            <AppInput
              v-model="name"
              label="素材库名称"
              placeholder="输入素材库名称"
              :maxlength="200"
              required
            />

            <div class="row-2">
              <AppSelect
                v-model="teamGroupId"
                label="团队"
                :options="teamOptions"
              />
              <AppSelect
                v-model="accessType"
                label="访问设置"
                :options="accessOptions"
              />
            </div>

            <AppTextarea
              v-model="description"
              label="描述(可选)"
              placeholder="这个素材库用来存放..."
              :rows="3"
              :maxlength="500"
            />

            <p v-if="errorMessage" class="dlg-error">{{ errorMessage }}</p>

            <footer class="dlg-foot">
              <button
                type="button"
                class="btn-cancel"
                :disabled="submitting"
                @click="emit('close')"
              >
                取消
              </button>
              <button type="submit" class="btn-create" :disabled="submitting">
                {{ submitting ? '创建中…' : '创建素材库' }}
              </button>
            </footer>
          </form>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.dlg-backdrop {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-overlay-strong);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
  padding: var(--s-4);
}

.dlg {
  width: 480px;
  max-width: 100%;
  max-height: 85vh;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: 14px;
  box-shadow: 0 8px 40px rgba(0, 0, 0, 0.12);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.dlg-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 24px 16px;
}

.dlg-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.dlg-close {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: var(--c-text-3);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.dlg-close:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.dlg-body {
  padding: 0 24px 20px;
  display: grid;
  gap: 16px;
  overflow-y: auto;
}

.row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.dlg-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-danger);
}

/* ---------- 底部操作按钮(原型精确:10px 20px, fs-13) ---------- */
.dlg-foot {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 4px;
}

.btn-cancel,
.btn-create {
  padding: 10px 20px;
  border-radius: 8px;
  font-size: 13px;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.btn-cancel {
  background: var(--c-surface);
  color: var(--c-text);
  border: 1px solid var(--c-border);
  font-weight: 500;
}

.btn-cancel:hover:not(:disabled) {
  background: var(--c-surface-2);
  border-color: var(--c-border-2);
}

.btn-cancel:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn-create {
  background: var(--c-primary);
  color: #fff;
  border: none;
  font-weight: 600;
}

.btn-create:hover:not(:disabled) {
  background: var(--c-primary-hover);
  box-shadow: var(--sh-primary-glow);
}

.btn-create:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* ---------- 过渡 ---------- */
.dlg-enter-active,
.dlg-leave-active {
  transition: opacity var(--dur-default) var(--ease-default);
}

.dlg-enter-from,
.dlg-leave-to {
  opacity: 0;
}

.dlg-enter-active .dlg,
.dlg-leave-active .dlg {
  transition: transform var(--dur-default) var(--ease-default),
              opacity var(--dur-default);
}

.dlg-enter-from .dlg,
.dlg-leave-to .dlg {
  transform: translateY(20px) scale(0.96);
  opacity: 0;
}
</style>
