<script setup lang="ts">
import { computed } from 'vue'
import { FolderClosed, Hash, Activity, Search, X } from 'lucide-vue-next'
import type { AssetQuickFilter } from '@/types/asset'

const props = defineProps<{
  folderName: string | null
  folderPath?: string | null
  quickFilter: AssetQuickFilter
  quickFilterLabel: string
  tags: string[]
  keyword: string
}>()

const emit = defineEmits<{
  (e: 'clear-folder'): void
  (e: 'clear-quick-filter'): void
  (e: 'remove-tag', tag: string): void
  (e: 'clear-keyword'): void
  (e: 'clear-all'): void
}>()

const hasFolder = computed(() => props.folderName != null)
const hasQuickFilter = computed(() => props.quickFilter !== 'all')
const hasTags = computed(() => props.tags.length > 0)
const hasKeyword = computed(() => props.keyword.trim().length > 0)

const isEmpty = computed(
  () => !hasFolder.value && !hasQuickFilter.value && !hasTags.value && !hasKeyword.value,
)
</script>

<template>
  <div v-if="!isEmpty" class="afb">
    <span class="afb-label">已激活筛选</span>

    <button v-if="hasFolder" type="button" class="afb-chip afb-chip-folder" @click="emit('clear-folder')">
      <FolderClosed :size="12" :stroke-width="1.5" />
      <span>{{ folderPath ?? folderName }}</span>
      <X :size="12" :stroke-width="1.75" class="afb-chip-x" />
    </button>

    <button
      v-for="t in tags"
      :key="t"
      type="button"
      class="afb-chip afb-chip-tag"
      @click="emit('remove-tag', t)"
    >
      <Hash :size="12" :stroke-width="1.5" />
      <span>{{ t }}</span>
      <X :size="12" :stroke-width="1.75" class="afb-chip-x" />
    </button>

    <button v-if="hasQuickFilter" type="button" class="afb-chip afb-chip-qf" @click="emit('clear-quick-filter')">
      <Activity :size="12" :stroke-width="1.5" />
      <span>{{ quickFilterLabel }}</span>
      <X :size="12" :stroke-width="1.75" class="afb-chip-x" />
    </button>

    <button v-if="hasKeyword" type="button" class="afb-chip afb-chip-kw" @click="emit('clear-keyword')">
      <Search :size="12" :stroke-width="1.5" />
      <span>"{{ keyword }}"</span>
      <X :size="12" :stroke-width="1.75" class="afb-chip-x" />
    </button>

    <button type="button" class="afb-clear-all" @click="emit('clear-all')">
      清空全部
    </button>
  </div>
</template>

<style scoped>
.afb {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
}

.afb-label {
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  margin-right: var(--s-1);
}

.afb-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px 3px 8px;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  color: var(--c-text);
  font-size: var(--fs-12);
  font-family: inherit;
  border-radius: 999px;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.afb-chip:hover {
  border-color: var(--c-danger);
  color: var(--c-danger);
}

.afb-chip:hover .afb-chip-x {
  color: var(--c-danger);
}

.afb-chip-x {
  color: var(--c-text-3);
  margin-left: 2px;
}

.afb-chip-folder {
  background: #FFF4E5;
  border-color: #FFE0B3;
  color: #CC6A00;
}

.afb-chip-tag {
  background: var(--c-primary-bg);
  border-color: rgba(212, 175, 55, 0.2);
  color: var(--c-primary);
}

.afb-chip-qf {
  background: #E6FAEA;
  border-color: rgba(47, 169, 90, 0.25);
  color: #1F7A35;
}

.afb-chip-kw {
  background: #F3E8FF;
  border-color: rgba(139, 92, 246, 0.25);
  color: #7A2FBF;
}

.afb-clear-all {
  margin-left: auto;
  appearance: none;
  background: none;
  border: none;
  color: var(--c-text-3);
  font-size: var(--fs-12);
  font-family: inherit;
  cursor: pointer;
  padding: 3px var(--s-2);
  border-radius: var(--r-sm);
  transition: all var(--dur-fast);
}

.afb-clear-all:hover {
  color: var(--c-danger);
  background: var(--c-danger-bg);
}
</style>
