<script setup lang="ts">
import { computed, ref, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ChevronDown, FolderOpen, Plus, Check, Search, Settings2 } from 'lucide-vue-next'
import { storeToRefs } from 'pinia'
import { useLibraryStore } from '@/stores/library'
import { AppPopover } from '@/components/primitives'
import type { LibraryDTO, LibraryAccessType } from '@/types/library'

const router = useRouter()

const store = useLibraryStore()
const { libraries, currentLibrary, currentLibraryId, loading } = storeToRefs(store)

const open = ref(false)
const searchQuery = ref('')
const searchInput = ref<HTMLInputElement | null>(null)

const emit = defineEmits<{
  (e: 'create'): void
  (e: 'change', id: number): void
}>()

function pick(id: number) {
  if (currentLibraryId.value !== id) {
    store.select(id)
    emit('change', id)
  }
  open.value = false
  searchQuery.value = ''
}

function onCreate() {
  open.value = false
  emit('create')
}

function onManage() {
  open.value = false
  router.push({ name: 'library-manage' })
}

// 打开下拉时自动聚焦搜索框
watch(open, (isOpen) => {
  if (isOpen) {
    nextTick(() => searchInput.value?.focus())
  } else {
    searchQuery.value = ''
  }
})

const placeholder = computed(() =>
  loading.value ? '加载中…' : '暂无素材库'
)

// 原型图:5 种渐变配色,按 id 取模稳定分配
const gradients = [
  'linear-gradient(135deg, #D4AF37, #E6C558)',
  'linear-gradient(135deg, #E89200, #E11D74)',
  'linear-gradient(135deg, #2FA95A, #34C074)',
  'linear-gradient(135deg, #8B5CF6, #5856D6)',
  'linear-gradient(135deg, #667eea, #764ba2)',
]
function gradientFor(id: number): string {
  return gradients[id % gradients.length]
}

function initialOf(name: string): string {
  const trimmed = name?.trim() ?? ''
  if (!trimmed) return '?'
  // 中文取首字,英文取首字母大写
  return trimmed.slice(0, 1)
}

const accessLabel: Record<LibraryAccessType, string> = {
  team:    '工作区可见',
  group:   '指定组可见',
  private: '仅自己可见',
}

function metaOf(lib: LibraryDTO): string {
  const access = accessLabel[lib.accessType] ?? '可见'
  return `${access} · ${lib.libraryId}`
}

const filteredLibraries = computed<LibraryDTO[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return libraries.value
  return libraries.value.filter(
    (lib) =>
      lib.name.toLowerCase().includes(q) ||
      lib.libraryId.toLowerCase().includes(q)
  )
})
</script>

<template>
  <div class="ls">
    <AppPopover
      :open="open"
      side="bottom"
      align="start"
      :offset="6"
      @update:open="(v) => (open = v)"
    >
      <template #trigger>
        <button
          type="button"
          class="ls-trigger"
          :class="{ 'ls-trigger-open': open }"
        >
          <FolderOpen :size="16" :stroke-width="1.5" class="ls-icon" />
          <span class="ls-name">{{ currentLibrary?.name ?? placeholder }}</span>
          <ChevronDown
            :size="14"
            :stroke-width="1.5"
            class="ls-chev"
            :class="{ 'ls-chev-up': open }"
          />
        </button>
      </template>

      <div class="ls-panel">
        <!-- 顶部:搜索框 -->
        <div class="ls-search">
          <Search :size="12" :stroke-width="1.5" class="ls-search-icon" />
          <input
            ref="searchInput"
            v-model="searchQuery"
            type="text"
            class="ls-search-input"
            placeholder="搜索素材库..."
          />
        </div>

        <!-- 列表 -->
        <div class="ls-list">
          <div v-if="libraries.length === 0" class="ls-empty">
            当前工作区还没有素材库
          </div>
          <div
            v-else-if="filteredLibraries.length === 0"
            class="ls-empty"
          >
            没有匹配的素材库
          </div>
          <template v-else>
            <button
              v-for="lib in filteredLibraries"
              :key="lib.id"
              type="button"
              class="ls-item"
              :class="{ 'ls-item-active': lib.id === currentLibraryId }"
              @click="pick(lib.id)"
            >
              <div class="ls-item-logo" :style="{ background: gradientFor(lib.id) }">
                {{ initialOf(lib.name) }}
              </div>
              <div class="ls-item-text">
                <div class="ls-item-name">{{ lib.name }}</div>
                <div class="ls-item-meta">{{ metaOf(lib) }}</div>
              </div>
              <Check
                v-if="lib.id === currentLibraryId"
                :size="14"
                :stroke-width="2"
                class="ls-item-check"
              />
            </button>
          </template>
        </div>

        <!-- 底部:操作链接 -->
        <div class="ls-foot">
          <button type="button" class="ls-foot-create" @click="onCreate">
            <Plus :size="12" :stroke-width="2" />
            新建素材库
          </button>
          <button type="button" class="ls-foot-manage" @click="onManage">
            <Settings2 :size="12" :stroke-width="1.5" />
            管理素材库
          </button>
        </div>
      </div>
    </AppPopover>
  </div>
</template>

<style scoped>
.ls {
  width: 100%;
  min-width: 0;
}

.ls-trigger {
  width: 100%;
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: 6px 10px;
  background: var(--c-primary-bg);
  border: 1.5px solid var(--c-primary);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-primary);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.ls-trigger:hover {
  background: #DEEBFD;
}

.ls-trigger-open,
.ls-trigger[data-state='open'] {
  box-shadow: var(--sh-focus);
}

.ls-icon {
  color: var(--c-primary);
  flex-shrink: 0;
}

.ls-name {
  flex: 1;
  min-width: 0;
  text-align: left;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ls-chev {
  color: var(--c-primary);
  transition: transform var(--dur-fast);
  flex-shrink: 0;
}

.ls-chev-up {
  transform: rotate(180deg);
}

/* ---------- 下拉面板 ---------- */
.ls-panel {
  width: 280px;
  background: var(--c-surface);
  border-radius: var(--r-md);
  overflow: hidden;
  /* 面板容器由 AppPopover 提供阴影/边框;此处只做内部布局 */
}

.ls-search {
  display: flex;
  align-items: center;
  gap: 4px;
  margin: 8px 12px;
  padding: 5px 10px;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: 6px;
  transition: border-color var(--dur-fast);
}

.ls-search:focus-within {
  border-color: var(--c-primary);
}

.ls-search-icon {
  color: var(--c-text-3);
  flex-shrink: 0;
}

.ls-search-input {
  flex: 1;
  min-width: 0;
  border: none;
  background: transparent;
  outline: none;
  font-size: var(--fs-11);
  color: var(--c-text);
}

.ls-search-input::placeholder {
  color: var(--c-text-3);
}

/* ---------- 列表 ---------- */
.ls-list {
  max-height: 240px;
  overflow-y: auto;
  padding-bottom: 4px;
}

.ls-empty {
  padding: var(--s-4) var(--s-3);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  text-align: center;
}

.ls-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: transparent;
  border: none;
  border-left: 3px solid transparent;
  cursor: pointer;
  text-align: left;
  transition: background var(--dur-fast);
}

.ls-item:hover:not(.ls-item-active) {
  background: var(--c-overlay-soft);
}

.ls-item-active {
  background: var(--c-primary-bg);
  border-left-color: var(--c-primary);
}

.ls-item-logo {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: var(--fs-12);
  font-weight: 700;
  box-shadow: var(--sh-1);
}

.ls-item-text {
  flex: 1;
  min-width: 0;
}

.ls-item-name {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ls-item-active .ls-item-name {
  font-weight: 600;
  color: var(--c-primary);
}

.ls-item-meta {
  font-size: 10px;
  color: var(--c-text-3);
  margin-top: 2px;
  font-family: var(--font-mono);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ls-item-active .ls-item-meta {
  color: var(--c-primary);
  opacity: 0.7;
}

.ls-item-check {
  color: var(--c-primary);
  flex-shrink: 0;
}

/* ---------- 底部操作 ---------- */
.ls-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 12px;
  border-top: 1px solid var(--c-border);
  background: var(--c-surface);
}

.ls-foot-create,
.ls-foot-manage {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: transparent;
  border: none;
  font-size: var(--fs-11);
  cursor: pointer;
  transition: color var(--dur-fast);
  padding: 2px 0;
}

.ls-foot-create {
  color: var(--c-primary);
  font-weight: 500;
}

.ls-foot-create:hover {
  color: var(--c-primary-hover);
}

.ls-foot-manage {
  color: var(--c-text-3);
}

.ls-foot-manage:hover {
  color: var(--c-text-2);
}
</style>
