<script setup lang="ts">
import { ref, computed } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { Search, Plus, Check } from 'lucide-vue-next'
import { listTags, createTag, type TagPresetDTO } from '@/api/tag'

const props = defineProps<{
  /** 当前已选中的标签名列表 */
  modelValue: string[]
}>()
const emit = defineEmits<{
  (e: 'update:modelValue', tags: string[]): void
}>()

const search = ref('')
const creating = ref(false)

const RECENT_KEY = 'reels-recent-tags'
const MAX_RECENT = 8

const recentTags = ref<string[]>([])

function loadRecentTags(): string[] {
  try { return JSON.parse(localStorage.getItem(RECENT_KEY) ?? '[]') }
  catch { return [] }
}

function saveRecentTags(tags: string[]) {
  localStorage.setItem(RECENT_KEY, JSON.stringify(tags))
}

function touchTag(name: string) {
  const list = recentTags.value.filter(t => t !== name)
  list.unshift(name)
  recentTags.value = list.slice(0, MAX_RECENT)
  saveRecentTags(recentTags.value)
}

const { data: allTags, refetch } = useQuery({
  queryKey: ['tag-presets'],
  queryFn: async () => {
    const res = await listTags()
    recentTags.value = loadRecentTags()
    return res.data.data
  },
})

const filteredTags = computed(() => {
  const q = search.value.trim().toLowerCase()
  const list = allTags.value ?? []
  if (!q) return list
  return list.filter(t => t.name.toLowerCase().includes(q))
})

/** 按 category 分组 */
const grouped = computed(() => {
  const map = new Map<string, TagPresetDTO[]>()
  for (const t of filteredTags.value) {
    const cat = t.category || '未分类'
    if (!map.has(cat)) map.set(cat, [])
    map.get(cat)!.push(t)
  }
  return map
})

const selectedSet = computed(() => new Set(props.modelValue))

function toggle(name: string) {
  const next = new Set(selectedSet.value)
  if (next.has(name)) next.delete(name)
  else {
    next.add(name)
    touchTag(name)
  }
  emit('update:modelValue', Array.from(next))
}

/** 搜索无结果时,回车创建新标签 */
async function onCreateTag() {
  const name = search.value.trim()
  if (!name || creating.value) return
  creating.value = true
  try {
    await createTag({ name })
    await refetch()
    // 自动选中新创建的标签
    if (!selectedSet.value.has(name)) {
      toggle(name)
    }
    search.value = ''
  } finally {
    creating.value = false
  }
}

/** 搜索框没匹配到任何预设 & 输入了内容 → 显示创建按钮 */
const showCreate = computed(() => {
  const q = search.value.trim()
  if (!q) return false
  return !(allTags.value ?? []).some(t => t.name.toLowerCase() === q.toLowerCase())
})

function tagColor(tag: TagPresetDTO) {
  if (!tag.color) return undefined
  return {
    background: tag.color + '18',
    color: tag.color,
    borderColor: tag.color + '30',
  }
}
</script>

<template>
  <div class="tp">
    <!-- 搜索框 -->
    <div class="tp-search">
      <Search :size="14" :stroke-width="1.5" class="tp-search-icon" />
      <input
        v-model="search"
        type="text"
        placeholder="搜索或创建标签…"
        class="tp-search-input"
        @keydown.enter="showCreate ? onCreateTag() : undefined"
      />
    </div>

    <!-- 创建新标签提示 -->
    <button
      v-if="showCreate"
      type="button"
      class="tp-create"
      :disabled="creating"
      @click="onCreateTag"
    >
      <Plus :size="14" :stroke-width="1.5" />
      <span>创建「{{ search.trim() }}」</span>
    </button>

    <!-- 最近使用 -->
    <div v-if="recentTags.length > 0 && !search.trim()" class="tp-recent">
      <div class="tp-category">最近使用</div>
      <div class="tp-recent-tags">
        <button
          v-for="t in recentTags"
          :key="t"
          type="button"
          class="tp-tag"
          :class="{ 'tp-tag-active': selectedSet.has(t) }"
          @click="toggle(t)"
        >
          <span class="tp-tag-name">{{ t }}</span>
          <Check v-if="selectedSet.has(t)" :size="12" :stroke-width="2" class="tp-tag-check" />
        </button>
      </div>
    </div>

    <!-- 标签列表 -->
    <div class="tp-list">
      <template v-for="[category, tags] in grouped" :key="category">
        <div v-if="grouped.size > 1" class="tp-category">{{ category }}</div>
        <button
          v-for="t in tags"
          :key="t.id"
          type="button"
          class="tp-tag"
          :class="{ 'tp-tag-active': selectedSet.has(t.name) }"
          :style="tagColor(t)"
          @click="toggle(t.name)"
        >
          <span class="tp-tag-name">{{ t.name }}</span>
          <Check v-if="selectedSet.has(t.name)" :size="12" :stroke-width="2" class="tp-tag-check" />
        </button>
      </template>

      <div v-if="filteredTags.length === 0 && !showCreate" class="tp-empty">
        暂无预设标签
      </div>
    </div>
  </div>
</template>

<style scoped>
.tp {
  display: flex;
  flex-direction: column;
  width: 260px;
  max-height: 320px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-menu);
  overflow: hidden;
}

.tp-search {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-3);
  border-bottom: 1px solid var(--c-border);
}

.tp-search-icon {
  flex-shrink: 0;
  color: var(--c-text-3);
}

.tp-search-input {
  flex: 1;
  border: none;
  outline: none;
  background: transparent;
  font-size: var(--fs-13);
  color: var(--c-text);
  font-family: inherit;
}

.tp-search-input::placeholder {
  color: var(--c-text-3);
}

.tp-create {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  margin: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  color: var(--c-primary);
  background: var(--c-primary-bg);
  text-align: left;
  transition: background var(--dur-fast) var(--ease-default);
}

.tp-create:hover {
  background: rgba(212, 175, 55, 0.15);
}

.tp-list {
  flex: 1;
  overflow-y: auto;
  padding: var(--s-2);
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-1);
  align-content: flex-start;
}

.tp-category {
  width: 100%;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  padding: var(--s-1) var(--s-1) 0;
  margin-top: var(--s-1);
}

.tp-category:first-child {
  margin-top: 0;
}

.tp-recent {
  width: 100%;
  padding: var(--s-2) var(--s-2) 0;
  border-bottom: 1px solid var(--c-border);
}

.tp-recent-tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-1);
  padding-bottom: var(--s-1);
}

.tp-tag {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-weight: 500;
  background: var(--c-overlay-medium);
  color: var(--c-text-2);
  border: 1px solid transparent;
  transition: all var(--dur-fast) var(--ease-default);
  cursor: pointer;
}

.tp-tag:hover {
  background: var(--c-overlay-soft);
  border-color: var(--c-border);
}

.tp-tag-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: rgba(212, 175, 55, 0.2);
  font-weight: 600;
}

.tp-tag-name {
  max-width: 140px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tp-tag-check {
  flex-shrink: 0;
}

.tp-empty {
  width: 100%;
  text-align: center;
  font-size: var(--fs-12);
  color: var(--c-text-3);
  padding: var(--s-4) 0;
}
</style>
