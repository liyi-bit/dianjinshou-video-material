<script setup lang="ts">
import { computed, ref } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { Hash, Search as SearchIcon } from 'lucide-vue-next'
import { listTagsGrouped, type TagPresetDTO } from '@/api/tag'

const props = defineProps<{
  selected: string[]
  disabled?: boolean
}>()

const emit = defineEmits<{
  (e: 'toggle', tag: string): void
  (e: 'clear'): void
}>()

function onChipClick(name: string) {
  if (props.disabled) return
  emit('toggle', name)
}

const groupedQ = useQuery({
  queryKey: ['tags-grouped'],
  queryFn: async () => (await listTagsGrouped()).data.data,
  staleTime: 60_000,
})

const search = ref('')

const filteredGroups = computed<Record<string, TagPresetDTO[]>>(() => {
  const raw = groupedQ.data.value ?? {}
  const kw = search.value.trim().toLowerCase()
  if (!kw) return raw
  const out: Record<string, TagPresetDTO[]> = {}
  for (const [group, tags] of Object.entries(raw)) {
    const hit = tags.filter((t) => t.name.toLowerCase().includes(kw))
    if (hit.length > 0) out[group] = hit
  }
  return out
})

const selectedSet = computed(() => new Set(props.selected))
const totalCount = computed(() =>
  Object.values(groupedQ.data.value ?? {}).reduce((a, b) => a + b.length, 0)
)

const trimmed = computed(() => search.value.trim())

const presetNameSet = computed(
  () => new Set(Object.values(groupedQ.data.value ?? {}).flat().map((t) => t.name))
)

const exactHit = computed(
  () => trimmed.value.length > 0 && presetNameSet.value.has(trimmed.value)
)

const canAddCustom = computed(
  () =>
    trimmed.value.length > 0 &&
    !exactHit.value &&
    !selectedSet.value.has(trimmed.value)
)

const customSelected = computed(() =>
  props.selected.filter((n) => !presetNameSet.value.has(n))
)

function onSearchEnter() {
  if (props.disabled) return
  const v = trimmed.value
  if (!v) return
  if (selectedSet.value.has(v)) {
    search.value = ''
    return
  }
  emit('toggle', v)
  search.value = ''
}

function onSearchEsc() {
  search.value = ''
}
</script>

<template>
  <div class="tfp" :class="{ 'tfp-disabled': disabled }">
    <header class="tfp-head">
      <Hash :size="13" :stroke-width="1.5" class="tfp-head-icon" />
      <span class="tfp-head-title">标签筛选</span>
      <span v-if="selected.length > 0" class="tfp-head-badge">{{ selected.length }}</span>
      <button
        v-if="selected.length > 0 && !disabled"
        type="button"
        class="tfp-clear"
        @click="emit('clear')"
      >
        清空
      </button>
    </header>

    <div v-if="disabled" class="tfp-locked">
      已选「未标签」筛选 · 与具体标签互斥
    </div>

    <div class="tfp-search">
      <SearchIcon :size="12" :stroke-width="1.5" class="tfp-search-icon" />
      <input
        v-model="search"
        type="text"
        class="tfp-search-input"
        placeholder="搜索或输入标签，回车添加…"
        :disabled="disabled"
        @keydown.enter.prevent="onSearchEnter"
        @keydown.esc.prevent="onSearchEsc"
      />
    </div>

    <button
      v-if="canAddCustom && !disabled"
      type="button"
      class="tfp-add-custom"
      @click="onSearchEnter"
    >
      <span class="tfp-add-custom-plus">+</span>
      <span class="tfp-add-custom-label">
        添加 <span class="tfp-add-custom-val">"{{ trimmed }}"</span> 作为自定义筛选
      </span>
    </button>

    <div v-if="groupedQ.isLoading.value" class="tfp-state">加载中…</div>
    <div v-else-if="groupedQ.isError.value" class="tfp-state tfp-state-err">加载失败</div>
    <div
      v-else-if="totalCount === 0 && customSelected.length === 0"
      class="tfp-state"
    >
      暂无标签 · 给素材打标签或在上方输入后回车自定义
    </div>

    <div v-else class="tfp-groups">
      <div v-for="(tags, group) in filteredGroups" :key="group" class="tfp-group">
        <div v-if="group" class="tfp-group-label">{{ group }}</div>
        <div class="tfp-chips">
          <button
            v-for="t in tags"
            :key="t.id"
            type="button"
            class="tfp-chip"
            :class="{ 'tfp-chip-on': selectedSet.has(t.name) }"
            :disabled="disabled"
            @click="onChipClick(t.name)"
          >
            {{ t.name }}
            <span v-if="t.usageCount > 0" class="tfp-chip-count">{{ t.usageCount }}</span>
          </button>
        </div>
      </div>

      <div v-if="customSelected.length > 0" class="tfp-group tfp-group-custom">
        <div class="tfp-group-label">自定义筛选</div>
        <div class="tfp-chips">
          <button
            v-for="n in customSelected"
            :key="n"
            type="button"
            class="tfp-chip tfp-chip-custom tfp-chip-on"
            :disabled="disabled"
            :title="`点击移除 ${n}`"
            @click="onChipClick(n)"
          >
            # {{ n }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.tfp {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-3) var(--s-4);
}

.tfp-disabled {
  opacity: 0.55;
  pointer-events: auto;
}

.tfp-disabled .tfp-chips {
  pointer-events: none;
}

.tfp-locked {
  margin: 0 var(--s-1);
  padding: 6px 8px;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  background: var(--c-surface-2);
  border: 1px dashed var(--c-border);
  border-radius: var(--r-sm);
  text-align: center;
  line-height: 1.4;
}

.tfp-head {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  padding: 0 var(--s-1);
}

.tfp-head-icon {
  color: var(--c-text-3);
}

.tfp-head-title {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.tfp-head-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 16px;
  height: 16px;
  padding: 0 5px;
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-11);
  font-weight: 600;
  border-radius: 999px;
  font-variant-numeric: tabular-nums;
}

.tfp-clear {
  margin-left: auto;
  appearance: none;
  background: none;
  border: none;
  color: var(--c-text-3);
  font-size: var(--fs-11);
  font-family: inherit;
  cursor: pointer;
  padding: 2px 6px;
  border-radius: var(--r-sm);
}

.tfp-clear:hover {
  color: var(--c-primary);
  background: var(--c-primary-bg);
}

.tfp-search {
  position: relative;
  padding: 0 var(--s-1);
}

.tfp-search-icon {
  position: absolute;
  left: calc(var(--s-1) + var(--s-2));
  top: 50%;
  transform: translateY(-50%);
  color: var(--c-text-3);
}

.tfp-search-input {
  width: 100%;
  height: 28px;
  padding: 0 var(--s-2) 0 26px;
  background: var(--c-surface-2);
  border: 1px solid transparent;
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  color: var(--c-text);
  font-family: inherit;
  transition: all var(--dur-fast);
}

.tfp-search-input:focus {
  outline: none;
  background: var(--c-surface);
  border-color: var(--c-primary);
}

.tfp-search-input:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.tfp-add-custom {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 var(--s-1);
  padding: 6px 10px;
  background: var(--c-primary-bg);
  border: 1px dashed var(--c-primary);
  border-radius: var(--r-sm);
  color: var(--c-primary);
  font-size: var(--fs-12);
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
  text-align: left;
}

.tfp-add-custom:hover {
  background: color-mix(in srgb, var(--c-primary) 14%, transparent);
}

.tfp-add-custom-plus {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  border-radius: 999px;
  background: var(--c-primary);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  line-height: 1;
}

.tfp-add-custom-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tfp-add-custom-val {
  font-weight: 600;
}

.tfp-state {
  padding: var(--s-3) var(--s-2);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  text-align: center;
}

.tfp-state-err {
  color: var(--c-danger);
}

.tfp-groups {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  max-height: 360px;
  overflow-y: auto;
}

.tfp-group {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
  padding: 0 var(--s-1);
}

.tfp-group-label {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 500;
}

.tfp-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.tfp-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  background: var(--c-surface-2);
  border: 1px solid transparent;
  color: var(--c-text-2);
  font-size: var(--fs-11);
  font-family: inherit;
  border-radius: 999px;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.tfp-chip:hover:not(.tfp-chip-on) {
  background: var(--c-surface);
  border-color: var(--c-border-2);
  color: var(--c-text);
}

.tfp-chip-on {
  background: var(--c-primary);
  color: #fff;
  font-weight: 500;
}

.tfp-chip-count {
  font-size: 9px;
  opacity: 0.65;
  font-variant-numeric: tabular-nums;
}

.tfp-chip-on .tfp-chip-count {
  opacity: 0.85;
}

.tfp-group-custom {
  padding-top: var(--s-2);
  margin-top: var(--s-1);
  border-top: 1px dashed var(--c-border);
}

.tfp-chip-custom {
  background: var(--c-primary-bg);
  border: 1px dashed var(--c-primary);
  color: var(--c-primary);
}

.tfp-chip-custom:hover:not(:disabled) {
  background: color-mix(in srgb, var(--c-primary) 14%, transparent);
  border-color: var(--c-primary);
  color: var(--c-primary);
}

.tfp-chip-custom.tfp-chip-on {
  background: var(--c-primary);
  border-style: solid;
  color: #fff;
}
</style>
