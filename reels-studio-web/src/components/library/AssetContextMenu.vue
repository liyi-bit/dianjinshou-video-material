<script setup lang="ts">
import { ref, watch, onBeforeUnmount, nextTick, computed } from 'vue'
import {
  FolderPlus, Download, Pencil,
  Copy, Brain, Clapperboard, Sparkles,
  Trash2, RotateCcw,
  Tag, Clock, CheckCircle2, Flame,
} from 'lucide-vue-next'
import type { AssetListItemDTO } from '@/types/asset'

const props = defineProps<{
  asset: AssetListItemDTO | null
  x: number
  y: number
  visible: boolean
  mode?: 'normal' | 'trash'
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'action', action: string, asset: AssetListItemDTO): void
}>()

const menuRef = ref<HTMLDivElement | null>(null)
const posX = ref(0)
const posY = ref(0)

watch(() => props.visible, async (v) => {
  if (!v) return
  // 先放到点击位置，nextTick 后修正溢出
  posX.value = props.x
  posY.value = props.y
  await nextTick()
  clampToViewport()
})

function clampToViewport() {
  const el = menuRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const vw = window.innerWidth
  const vh = window.innerHeight
  if (rect.right > vw - 8) posX.value -= rect.right - vw + 8
  if (rect.bottom > vh - 8) posY.value -= rect.bottom - vh + 8
  if (posX.value < 8) posX.value = 8
  if (posY.value < 8) posY.value = 8
}

function onClickOutside(e: MouseEvent) {
  if (menuRef.value && !menuRef.value.contains(e.target as Node)) {
    emit('close')
  }
}

function onEsc(e: KeyboardEvent) {
  if (e.key === 'Escape') emit('close')
}

watch(() => props.visible, (v) => {
  if (v) {
    document.addEventListener('mousedown', onClickOutside, true)
    document.addEventListener('keydown', onEsc, true)
  } else {
    document.removeEventListener('mousedown', onClickOutside, true)
    document.removeEventListener('keydown', onEsc, true)
  }
})

onBeforeUnmount(() => {
  document.removeEventListener('mousedown', onClickOutside, true)
  document.removeEventListener('keydown', onEsc, true)
})

function act(action: string) {
  if (props.asset) emit('action', action, props.asset)
  emit('close')
}

interface MenuItem {
  key: string
  label: string
  icon: unknown
  danger?: boolean
  highlight?: boolean
  /** 如果设置,当前素材的 reviewStatus === active 时该项高亮为已选中 */
  active?: string
}

const normalItems: (MenuItem | 'sep' | 'header')[] = [
  { key: 'add-to-folder',  label: '添加至文件夹...',    icon: FolderPlus },
  'sep',
  { key: 'ai-understand',  label: 'AI 素材理解',        icon: Brain, highlight: true },
  { key: 'ai-gen-script',  label: 'AI 生成脚本',        icon: Sparkles, highlight: true },
  { key: 'breakdown',      label: '进入拉片工作台',     icon: Clapperboard },
  'sep',
  { key: 'export',         label: '导出...',            icon: Download },
  { key: 'rename',         label: '重命名文件',         icon: Pencil },
  { key: 'duplicate',      label: '创建副本',           icon: Copy },
  'sep',
  'header',
  { key: 'status:untagged',      label: '未标签', icon: Tag,          active: 'untagged' },
  { key: 'status:not_analyzed',  label: '待拉片', icon: Clock,        active: 'not_analyzed' },
  { key: 'status:analyzed',      label: '已拉片', icon: CheckCircle2, active: 'analyzed' },
  { key: 'status:highlight',     label: '爆点',   icon: Flame,        active: 'highlight' },
  'sep',
  { key: 'trash',          label: '移至回收站',          icon: Trash2, danger: true },
]

const trashItems: (MenuItem | 'sep' | 'header')[] = [
  { key: 'restore',   label: '恢复',           icon: RotateCcw },
]

const mainItems = computed(() => props.mode === 'trash' ? trashItems : normalItems)
</script>

<template>
  <Teleport to="body">
    <div
      v-if="visible"
      ref="menuRef"
      class="ctx-menu"
      :style="{ left: posX + 'px', top: posY + 'px' }"
    >
      <template v-for="(item, i) in mainItems" :key="i">
        <div v-if="item === 'sep'" class="ctx-sep" />
        <div v-else-if="item === 'header'" class="ctx-header">标记为</div>
        <div
          v-else
          class="ctx-item"
          :class="{
            'ctx-item-danger': item.danger,
            'ctx-item-highlight': item.highlight,
            'ctx-item-active': item.active && asset?.reviewStatus === item.active,
          }"
          @click="act(item.key)"
        >
          <component :is="item.icon" :size="14" :stroke-width="1.5" />
          <span class="ctx-item-label">{{ item.label }}</span>
          <span
            v-if="item.active && asset?.reviewStatus === item.active"
            class="ctx-item-check"
          >✓</span>
        </div>
      </template>
    </div>
  </Teleport>
</template>

<style scoped>
.ctx-menu {
  position: fixed;
  z-index: 999;
  min-width: 200px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-4);
  padding: var(--s-1) 0;
  font-size: var(--fs-13);
  color: var(--c-text);
}

.ctx-sep {
  height: 1px;
  background: var(--c-border);
  margin: var(--s-1) 0;
}

.ctx-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  cursor: pointer;
  transition: background var(--dur-fast);
  position: relative;
  white-space: nowrap;
}

.ctx-item:hover {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.ctx-item-label {
  flex: 1;
}

.ctx-item-danger {
  color: var(--c-danger);
}

.ctx-item-danger:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

.ctx-item-highlight {
  color: var(--c-purple);
  font-weight: 600;
}

.ctx-item-highlight:hover {
  background: rgba(120, 70, 220, 0.08);
  color: var(--c-purple);
}

.ctx-header {
  padding: var(--s-1) var(--s-3) 2px;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 600;
  letter-spacing: 0.04em;
}

.ctx-item-active {
  color: var(--c-primary);
  font-weight: 600;
}
.ctx-item-active:hover {
  color: var(--c-primary);
}
.ctx-item-check {
  color: var(--c-primary);
  font-weight: 700;
}

</style>
