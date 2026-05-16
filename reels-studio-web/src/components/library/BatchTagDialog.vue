<script setup lang="ts">
/**
 * 批量打标签 Dialog · 悬浮菜单「打标签」入口
 *
 * 交互:
 *   - 复用 TagPicker 选中若干标签
 *   - 确认后调 batchAddTags(追加写,不覆盖现有标签)
 *   - 成功后 emit done → LibraryPage refetch + clearSelection
 */
import { ref, watch } from 'vue'
import { Loader2 } from 'lucide-vue-next'
import AppDialog from '@/components/primitives/AppDialog.vue'
import TagPicker from './TagPicker.vue'
import { batchAddTags, updateAssetTags } from '@/api/tag'

const props = defineProps<{
  open: boolean
  assetIds: number[]
}>()
const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
  (e: 'done', affected: number): void
}>()

const picked = ref<string[]>([])
const submitting = ref(false)
const error = ref<string | null>(null)
const mode = ref<'append' | 'replace'>('append')

watch(
  () => props.open,
  (open) => {
    if (open) {
      picked.value = []
      error.value = null
      mode.value = 'append'
    }
  },
)

async function submit() {
  if (picked.value.length === 0) {
    error.value = '请选择至少一个标签'
    return
  }
  if (props.assetIds.length === 0) return
  submitting.value = true
  error.value = null
  try {
    let affected: number
    if (mode.value === 'replace') {
      // 替换模式：逐个素材替换标签
      await Promise.all(props.assetIds.map(id => updateAssetTags(id, picked.value)))
      affected = props.assetIds.length
    } else {
      // 追加模式
      const res = await batchAddTags(props.assetIds, picked.value)
      affected = res.data.data ?? props.assetIds.length
    }
    emit('done', affected)
    emit('update:open', false)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppDialog
    :open="open"
    title="批量打标签"
    :description="`将为 ${assetIds.length} 条素材追加以下标签`"
    size="md"
    @update:open="emit('update:open', $event)"
  >
    <div class="btd-body">
      <div class="btd-mode-toggle">
        <button
          type="button"
          class="btd-mode-btn"
          :class="{ 'btd-mode-btn--on': mode === 'append' }"
          @click="mode = 'append'"
        >追加</button>
        <button
          type="button"
          class="btd-mode-btn"
          :class="{ 'btd-mode-btn--on': mode === 'replace' }"
          @click="mode = 'replace'"
        >替换</button>
      </div>
      <TagPicker v-model="picked" class="btd-picker" />
      <div v-if="picked.length > 0" class="btd-preview">
        已选 {{ picked.length }} 个标签：
        <span v-for="t in picked" :key="t" class="btd-chip">{{ t }}</span>
      </div>
      <p v-if="error" class="btd-error">{{ error }}</p>
    </div>
    <template #footer>
      <div class="btd-footer">
        <button class="btn-secondary" :disabled="submitting" @click="emit('update:open', false)">
          取消
        </button>
        <button
          class="btn-primary"
          :disabled="submitting || picked.length === 0"
          @click="submit"
        >
          <Loader2 v-if="submitting" :size="13" :stroke-width="1.5" class="btd-spin" />
          {{ submitting ? '提交中…' : (mode === 'replace' ? `替换 ${assetIds.length} 条` : `追加到 ${assetIds.length} 条`) }}
        </button>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
.btd-body {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}
.btd-mode-toggle {
  display: flex;
  gap: 2px;
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  padding: 2px;
  width: fit-content;
}
.btd-mode-btn {
  padding: 4px 14px;
  border-radius: calc(var(--r-md) - 2px);
  border: none;
  background: transparent;
  color: var(--c-text-3);
  font-size: var(--fs-12);
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
}
.btd-mode-btn--on {
  background: var(--c-surface);
  color: var(--c-primary);
  box-shadow: var(--sh-1);
}
.btd-picker {
  /* TagPicker 原生 260px; 让它在 dialog 里铺满 */
  width: 100% !important;
  max-height: 280px !important;
}
.btd-preview {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}
.btd-chip {
  display: inline-flex;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: 11px;
  font-weight: 500;
}
.btd-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: rgba(217, 59, 48, 0.06);
  border-radius: var(--r-sm);
  padding: var(--s-2) var(--s-3);
  margin: 0;
}
.btd-footer {
  display: flex;
  justify-content: flex-end;
  gap: var(--s-3);
}
.btd-spin { animation: btd-rotate 0.8s linear infinite; }
@keyframes btd-rotate { to { transform: rotate(360deg); } }
</style>
