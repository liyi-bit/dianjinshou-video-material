<script setup lang="ts">
import { FolderOpen, Upload, Trash2 } from 'lucide-vue-next'

withDefaults(defineProps<{
  title?: string
  description?: string
  showUpload?: boolean
  isTrash?: boolean
}>(), {
  showUpload: true,
  isTrash: false,
})

defineEmits<{
  (e: 'upload'): void
}>()
</script>

<template>
  <div class="ae">
    <div class="ae-icon" :class="{ 'ae-icon-trash': isTrash }">
      <Trash2 v-if="isTrash" :size="36" :stroke-width="1.25" />
      <FolderOpen v-else :size="40" :stroke-width="1.25" />
    </div>
    <div class="ae-title">{{ title ?? (isTrash ? '回收站为空' : '这里还空着') }}</div>
    <div class="ae-desc">
      {{ description ?? (isTrash ? '移至回收站的素材会显示在这里，30 天后自动清理' : '上传本地视频，开始你的第一条素材') }}
    </div>
    <div v-if="showUpload" class="ae-actions">
      <button class="btn-primary" @click="$emit('upload')">
        <Upload :size="14" :stroke-width="1.5" />
        上传文件
      </button>
    </div>
  </div>
</template>

<style scoped>
.ae {
  background: var(--c-surface);
  border: 1px dashed var(--c-border-2);
  border-radius: var(--r-lg);
  padding: var(--s-12) var(--s-8);
  text-align: center;
  display: grid;
  gap: var(--s-3);
  justify-items: center;
}

.ae-icon {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  background: var(--c-surface-2);
  color: var(--c-text-3);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: var(--s-2);
}

.ae-icon-trash {
  color: var(--c-text-3);
}

.ae-title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.ae-desc {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  max-width: 320px;
  line-height: 1.5;
}

.ae-actions {
  display: flex;
  gap: var(--s-3);
  margin-top: var(--s-3);
}
</style>
