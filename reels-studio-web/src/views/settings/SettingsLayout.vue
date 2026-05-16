<script setup lang="ts">
/**
 * 系统设置框架 · TASK-M1-016 / TASK-SETTINGS-AI-MODEL
 *
 * 两栏布局:左子页导航 + 右 router-view
 * 嵌在 AppLayout 的 main 区,所以 GlobalHeader + SideNav 仍然可见。
 *
 * 子页:
 *   1. 工作区     → /settings/workspace
 *   2. AI 模型    → /settings/ai-model
 *
 * 设计系统参考:collab/design-system/DESIGN.md
 */
import { RouterView, RouterLink } from 'vue-router'
import { Settings, Sparkles, Puzzle, ShieldCheck, UserCircle } from 'lucide-vue-next'
import { useWorkspaceStore } from '@/stores/workspace'
import { computed } from 'vue'
import type { SettingsSubpage } from '@/types/settings'

interface SubpageItem extends SettingsSubpage {
  icon: unknown
}

const workspace = useWorkspaceStore()
const isAdmin = computed(() => workspace.current?.myRole === 'org_admin')

const allSubpages: SubpageItem[] = [
  // 个人信息对所有角色开放
  {
    key: 'profile',
    label: '个人信息',
    routePath: '/settings/profile',
    enabled: true,
    icon: UserCircle,
  },
  // 以下仅 org_admin 可见(与 router.beforeEach 保持一致)
  {
    key: 'workspace',
    label: '工作区',
    routePath: '/settings/workspace',
    enabled: true,
    icon: Settings,
  },
  {
    key: 'ai-model',
    label: 'AI 模型',
    routePath: '/settings/ai-model',
    enabled: true,
    icon: Sparkles,
  },
  {
    key: 'extension',
    label: '浏览器插件',
    routePath: '/settings/extension',
    enabled: true,
    icon: Puzzle,
  },
  {
    key: 'permissions',
    label: '权限配置',
    routePath: '/settings/permissions',
    enabled: true,
    icon: ShieldCheck,
  },
]

const subpages = computed(() =>
  isAdmin.value ? allSubpages : allSubpages.filter(s => s.key === 'profile'),
)
</script>

<template>
  <div class="sl">
    <aside class="sl-side">
      <div class="sl-head">
        <div class="sl-title">系统设置</div>
        <div class="sl-sub">工作区 · AI 模型 · 浏览器插件 · 权限配置</div>
      </div>

      <nav class="sl-nav">
        <template v-for="item in subpages" :key="item.key">
          <RouterLink
            :to="item.routePath"
            class="sl-item"
            active-class="sl-item-active"
          >
            <component :is="item.icon" :size="16" :stroke-width="1.5" />
            <span>{{ item.label }}</span>
          </RouterLink>
        </template>
      </nav>
    </aside>

    <section class="sl-main">
      <RouterView />
    </section>
  </div>
</template>

<style scoped>
.sl {
  display: flex;
  gap: var(--s-4);
  min-height: calc(100vh - 120px);
}

.sl-side {
  width: 240px;
  min-width: 0;
  flex-shrink: 0;
  align-self: flex-start;
  position: sticky;
  top: var(--s-4);
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-5) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.sl-head {
  padding: 0 var(--s-2);
}

.sl-title {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.sl-sub {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-top: 2px;
}

.sl-nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.sl-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text);
  text-align: left;
  text-decoration: none;
  background: transparent;
  border: none;
  cursor: pointer;
  transition: background var(--dur-fast);
}

.sl-item:hover {
  background: var(--c-overlay-soft);
}

.sl-item-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 600;
}

.sl-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
</style>
