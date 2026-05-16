<script setup lang="ts">
import {
  TagsIcon,
  ClipboardList,
  CheckCircle2,
  Flame,
  Clock,
  LayoutGrid,
} from 'lucide-vue-next'
import type { AssetQuickFilter } from '@/types/asset'

defineProps<{
  value: AssetQuickFilter
  counts?: Partial<Record<AssetQuickFilter, number>>
}>()
const emit = defineEmits<{ (e: 'change', f: AssetQuickFilter): void }>()

type Item = { key: AssetQuickFilter; label: string; icon: unknown }
type Group = { title: string; items: Item[] }

// 分组说明:
// - 「全部」独立一行,任何时候都可以一键回到未筛选状态(逻辑闭环入口)
// - 审片 / 标注 / 时间 三个维度,组内互斥、组间也互斥(单选语义不变)
// - 回收站不在这里,它是视图模式切换,由侧栏底部单独入口承担
const allItem: Item = { key: 'all', label: '全部', icon: LayoutGrid }

const groups: Group[] = [
  {
    title: '审片',
    items: [
      { key: 'pending_review', label: '待拉片', icon: ClipboardList },
      { key: 'reviewed',       label: '已拉片', icon: CheckCircle2 },
    ],
  },
  {
    title: '标注',
    items: [
      { key: 'untagged',  label: '未标签', icon: TagsIcon },
      { key: 'highlight', label: '爆点',   icon: Flame },
    ],
  },
  {
    title: '时间',
    items: [
      { key: 'recent', label: '最近 7 天', icon: Clock },
    ],
  },
]
</script>

<template>
  <div class="qf">
    <div class="qf-group">快捷筛选</div>

    <button
      type="button"
      class="qf-item qf-item-all"
      :class="{ 'qf-item-active': value === allItem.key }"
      @click="emit('change', allItem.key)"
    >
      <component :is="allItem.icon" :size="14" :stroke-width="1.5" />
      <span class="qf-item-label">{{ allItem.label }}</span>
      <span v-if="counts?.[allItem.key] != null" class="qf-count">
        {{ counts[allItem.key] }}
      </span>
    </button>

    <template v-for="g in groups" :key="g.title">
      <div class="qf-sub">{{ g.title }}</div>
      <button
        v-for="f in g.items"
        :key="f.key"
        type="button"
        class="qf-item"
        :class="{ 'qf-item-active': value === f.key }"
        @click="emit('change', f.key)"
      >
        <component :is="f.icon" :size="14" :stroke-width="1.5" />
        <span class="qf-item-label">{{ f.label }}</span>
        <span v-if="counts?.[f.key] != null" class="qf-count">
          {{ counts[f.key] }}
        </span>
      </button>
    </template>
  </div>
</template>

<style scoped>
.qf {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.qf-group {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.06em;
  font-weight: 600;
  padding: var(--s-2) var(--s-3) var(--s-1);
}

.qf-sub {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 500;
  padding: var(--s-2) var(--s-3) 2px;
}

.qf-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text);
  text-align: left;
  transition: background var(--dur-fast);
}

.qf-item:hover {
  background: var(--c-overlay-soft);
}

.qf-item-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 600;
}

.qf-item-label {
  flex: 1;
}

.qf-count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  background: rgba(0, 0, 0, 0.06);
  padding: 1px 6px;
  border-radius: 8px;
  font-variant-numeric: tabular-nums;
}

.qf-item-active .qf-count {
  background: var(--c-primary);
  color: #fff;
}
</style>
