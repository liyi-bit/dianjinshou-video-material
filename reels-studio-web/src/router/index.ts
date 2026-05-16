import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/login/LoginPage.vue'),
    meta: { public: true },
  },
  {
    path: '/workspace-select',
    name: 'workspace-select',
    component: () => import('@/views/login/WorkspaceSelect.vue'),
    meta: { requiresAuth: true, skipWorkspaceCheck: true },
  },
  {
    path: '/',
    component: () => import('@/layouts/AppLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      { path: '', redirect: '/dashboard' },
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/dashboard/DashboardPage.vue'),
      },
      // M1 后续 Sprint 占位,先挂 ComingSoonPage 让 SideNav 能高亮
      {
        path: 'library',
        name: 'library',
        component: () => import('@/views/library/LibraryPage.vue'),
      },
      {
        path: 'library/manage',
        name: 'library-manage',
        component: () => import('@/views/library/LibraryManagePage.vue'),
      },
      {
        path: 'script',
        name: 'script',
        component: () => import('@/views/script/ScriptPage.vue'),
      },
      {
        // TASK-M2-004 TipTap 分镜编辑器(route-level code split)
        path: 'script/editor/:id',
        name: 'script-editor',
        component: () => import('@/views/script/ScriptEditorPage.vue'),
      },
      {
        path: 'script/view/:id',
        name: 'script-view',
        component: () => import('@/views/script/ScriptViewerPage.vue'),
      },
      {
        path: 'review',
        name: 'review',
        component: () => import('@/views/review/ReviewPage.vue'),
      },
      {
        path: 'review/:id',
        name: 'review-detail',
        component: () => import('@/views/review/ReviewDetailPage.vue'),
      },
      { path: 'finals', name: 'finals', component: () => import('@/views/finals/FinalsPage.vue') },
      { path: 'finals/:id', name: 'finals-detail', component: () => import('@/views/finals/FinalsDetailPage.vue') },
      {
        // P05 · 拉片工作台 · 第一版只通了爆点 AI 分析,样式 + 整体模式占坑
        path: 'breakdown/:assetId',
        name: 'breakdown',
        component: () => import('@/views/breakdown/BreakdownPage.vue'),
      },
      { path: 'publish', component: () => import('@/views/ComingSoonPage.vue') },
      { path: 'analytics', component: () => import('@/views/ComingSoonPage.vue') },
      {
        path: 'team',
        name: 'team',
        component: () => import('@/views/team/TeamPage.vue'),
      },
      {
        // Spike 路由 · TipTap M2-004 PoC · 仅用于风险验证,不进 SideNav 一级导航
        path: 'spike/tiptap',
        name: 'spike-tiptap',
        component: () => import('@/spikes/tiptap-m2-004/SpikePage.vue'),
      },
      {
        path: 'settings',
        component: () => import('@/views/settings/SettingsLayout.vue'),
        children: [
          { path: '', redirect: '/settings/profile' },
          {
            path: 'profile',
            name: 'settings-profile',
            component: () => import('@/views/settings/ProfilePanel.vue'),
          },
          {
            path: 'workspace',
            name: 'settings-workspace',
            component: () => import('@/views/settings/WorkspacePanel.vue'),
          },
          {
            path: 'ai-model',
            name: 'settings-ai-model',
            component: () => import('@/views/settings/AIModelPanel.vue'),
          },
          {
            path: 'permissions',
            name: 'settings-permissions',
            component: () => import('@/views/settings/PermissionsPanel.vue'),
          },
          {
            path: 'extension',
            name: 'settings-extension',
            component: () => import('@/views/settings/ExtensionPanel.vue'),
          },
        ],
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard',
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  const auth      = useAuthStore()
  const workspace = useWorkspaceStore()

  // ── 认证检查（原有逻辑）────────────────────────────────────
  if (to.meta.public) return true

  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return { name: 'login', query: { redirect_uri: to.fullPath } }
  }

  if (to.meta.requiresAuth && !to.meta.skipWorkspaceCheck && !workspace.hasWorkspace) {
    return { name: 'workspace-select' }
  }

  // ── 角色守卫（新增）──────────────────────────────────────────
  const role = workspace.current?.myRole ?? null

  // 非 admin 访问库管理 → 素材库
  if (to.path === '/library/manage' && role !== 'org_admin') {
    return { path: '/library' }
  }

  // 非 admin 访问团队管理 → 仪表盘
  if (to.path === '/team' && role !== 'org_admin') {
    return { path: '/dashboard' }
  }

  // 非 admin 访问设置 → 仪表盘
  // 例外:/settings/profile 是个人信息(更换邮箱等),所有角色都可访问
  if (
    to.path.startsWith('/settings') &&
    !to.path.startsWith('/settings/profile') &&
    role !== 'org_admin'
  ) {
    return { path: '/dashboard' }
  }

  // reviewer 访问脚本编辑器 → 脚本只读查看器（保留 id 参数）
  if (to.name === 'script-editor' && role === 'reviewer') {
    return { name: 'script-view', params: to.params, query: { redirectfrom: 'editor' } }
  }

  return true
})

export default router
