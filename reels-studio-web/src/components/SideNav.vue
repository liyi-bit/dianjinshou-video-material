<script setup lang="ts">
import { computed, watch, onMounted } from 'vue'
import { RouterLink } from 'vue-router'
import { storeToRefs } from 'pinia'
import {
  LayoutDashboard,
  FolderOpen,
  FileText,
  ClipboardCheck,
  Film,
  Clock,
  PanelLeftClose,
  PanelLeft,
  Film as IconAsset,
  FileText as IconScript,
  ClipboardCheck as IconReview,
} from 'lucide-vue-next'
import { useWorkspaceStore } from '@/stores/workspace'
import { useRecentAccessStore, type RecentType } from '@/stores/recent-access'
import { useUiPreferencesStore } from '@/stores/uiPreferences'

// 分发 / 数据 暂未做,先在导航中隐藏(路由保留,后续上线再放开)
const navItems = [
  { to: '/dashboard', label: '仪表盘', icon: LayoutDashboard },
  { to: '/library',   label: '素材库', icon: FolderOpen },
  { to: '/script',    label: '脚本',   icon: FileText },
  { to: '/review',    label: '审核',   icon: ClipboardCheck },
  { to: '/finals',    label: '成品',   icon: Film },
]

// UX-05 最近访问 · TASK-M1-018
const workspaceStore = useWorkspaceStore()
const recentStore = useRecentAccessStore()
const uiPrefs = useUiPreferencesStore()
const { currentId } = storeToRefs(workspaceStore)
const { items: recentItems } = storeToRefs(recentStore)
const { sideNavCollapsed } = storeToRefs(uiPrefs)

const recentIconMap: Record<RecentType, typeof IconAsset> = {
  asset: IconAsset,
  script: IconScript,
  review: IconReview,
}

const hasRecent = computed(() => recentItems.value.length > 0)

onMounted(() => {
  recentStore.bindWorkspace(currentId.value)
})

watch(currentId, (next) => {
  recentStore.bindWorkspace(next)
})
</script>

<template>
  <aside class="sb" :class="{ 'is-collapsed': sideNavCollapsed }">
    <!-- 顶部折叠切换按钮 -->
    <button
      type="button"
      class="sb-toggle"
      :title="sideNavCollapsed ? '展开导航' : '收起导航'"
      @click="uiPrefs.toggleSideNav()"
    >
      <component
        :is="sideNavCollapsed ? PanelLeft : PanelLeftClose"
        :size="16"
        :stroke-width="1.5"
      />
    </button>

    <!-- UX-05 最近访问 · 顶部区 · 仅在有记录时渲染,避免空段占位 -->
    <template v-if="hasRecent && !sideNavCollapsed">
      <div class="sb-group-label sb-group-label-recent">
        <Clock :size="12" :stroke-width="1.5" />
        最近访问
      </div>
      <nav class="sb-recent">
        <RouterLink
          v-for="r in recentItems"
          :key="`${r.type}-${r.id}`"
          :to="r.link"
          class="sb-recent-item"
          :title="r.title"
        >
          <component :is="recentIconMap[r.type]" :size="14" :stroke-width="1.5" />
          <span class="sb-recent-title">{{ r.title }}</span>
        </RouterLink>
      </nav>
      <div class="sb-divider" />
    </template>

    <div v-if="!sideNavCollapsed" class="sb-group-label">导航</div>
    <nav class="sb-nav">
      <RouterLink
        v-for="item in navItems"
        :key="item.to"
        :to="item.to"
        class="sb-item"
        active-class="sb-item-active"
        :title="sideNavCollapsed ? item.label : undefined"
      >
        <span class="sb-item-left">
          <component :is="item.icon" :size="16" :stroke-width="1.5" />
          <span class="sb-item-label">{{ item.label }}</span>
        </span>
        <span v-if="!sideNavCollapsed" class="sb-count">—</span>
      </RouterLink>
    </nav>

    <div v-if="!sideNavCollapsed" class="sb-foot">
      <div class="sb-foot-version">v3.5</div>
      <div class="sb-foot-build">build {{ new Date().toISOString().slice(0, 10) }}</div>
    </div>
  </aside>
</template>

<style scoped>
.sb {
  width: 220px;
  flex-shrink: 0;
  height: 100%;
  background: var(--c-bg);
  border-right: 1px solid var(--c-border);
  display: flex;
  flex-direction: column;
  padding: var(--s-4) var(--s-3);
  gap: var(--s-1);
  transition: width var(--dur-default) var(--ease-default);
}

.sb.is-collapsed {
  width: 60px;
  padding: var(--s-4) var(--s-2);
  align-items: stretch;
}

.sb-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  background: transparent;
  border: none;
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: background var(--dur-fast);
  align-self: flex-end;
  margin-bottom: var(--s-2);
}

.sb.is-collapsed .sb-toggle {
  align-self: center;
}

.sb-toggle:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.sb-group-label {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.06em;
  font-weight: 600;
  padding: var(--s-2) var(--s-3);
  margin-bottom: var(--s-1);
}

.sb-group-label-recent {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
}

.sb-recent {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-bottom: var(--s-2);
}

.sb-recent-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  color: var(--c-text-2);
  text-decoration: none;
  transition: all var(--dur-fast);
  min-width: 0;
}

.sb-recent-item:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.sb-recent-title {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sb-divider {
  height: 1px;
  background: var(--c-border);
  margin: var(--s-2) var(--s-3);
}

.sb-nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
}

.sb-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text);
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease-default);
  text-decoration: none;
}

.sb-item:hover {
  background: var(--c-overlay-soft);
}

.sb-item-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 600;
}

.sb-item-left {
  display: inline-flex;
  align-items: center;
  gap: var(--s-3);
  min-width: 0;
}

.sb.is-collapsed .sb-item {
  justify-content: center;
  padding: var(--s-2);
}

.sb.is-collapsed .sb-item-left {
  gap: 0;
}

.sb.is-collapsed .sb-item-label {
  display: none;
}

.sb-count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  background: var(--c-overlay-medium);
  padding: 1px var(--s-2);
  border-radius: 8px;
  font-weight: 500;
  flex-shrink: 0;
}

.sb-item-active .sb-count {
  background: var(--c-primary);
  color: white;
}

.sb-foot {
  margin-top: var(--s-4);
  padding: var(--s-3);
  border-top: 1px solid var(--c-border);
  display: grid;
  gap: 2px;
}

.sb-foot-version {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-2);
}

.sb-foot-build {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-family: var(--font-mono);
}
</style>
