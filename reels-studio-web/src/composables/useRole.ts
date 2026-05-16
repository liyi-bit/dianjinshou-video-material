// src/composables/useRole.ts
import { computed } from 'vue'
import { useWorkspaceStore } from '@/stores/workspace'
import { useAuthStore } from '@/stores/auth'
import type { WorkspaceRole } from '@/types/auth'

/**
 * 角色判断唯一入口。
 * 所有页面的 v-if 角色控制、路由守卫都从这里读取，禁止直接访问 workspace.current?.myRole 做判断。
 */
export function useRole() {
  const workspace = useWorkspaceStore()
  const auth = useAuthStore()

  const role = computed<WorkspaceRole | null>(() => workspace.current?.myRole ?? null)
  const myId = computed(() => auth.user?.id ?? null)
  const isSuperAdmin = computed(() => auth.user?.isSuperAdmin ?? false)

  const isAdmin    = computed(() => role.value === 'org_admin')
  const isCreator  = computed(() => role.value === 'creator')
  const isReviewer = computed(() => role.value === 'reviewer')

  // ── 组合能力判断 ──────────────────────────────────────────
  /** 可以新建/编辑脚本 */
  const canCreateScript = computed(() => role.value === 'org_admin' || role.value === 'creator')
  /** 可以执行审核（打批注 + 提交结论） */
  const canReview = computed(() => role.value === 'org_admin' || role.value === 'reviewer')
  /** 可以管理素材库结构（新建库/文件夹） */
  const canManageLibrary = computed(() => role.value === 'org_admin')
  /** 可以管理文件夹（新建/重命名/删除） */
  const canManageFolder = computed(() => role.value !== null)
  /** 可以上传/提交成品 */
  const canUploadFinal = computed(() => role.value === 'org_admin' || role.value === 'creator')
  /** 可以访问团队管理和系统设置 */
  const canManageTeam = computed(() => role.value === 'org_admin')

  // ── 带所有权的删除判断 ────────────────────────────────────
  /** 可以删除脚本：admin 全权，creator 只能删自己的 */
  function canDeleteScript(item: { createdBy: { id: number } }) {
    if (isAdmin.value) return true
    return canCreateScript.value && item.createdBy.id === myId.value
  }
  /** 可以删除成品：admin 全权，creator 只能删自己的 */
  function canDeleteFinal(item: { createdBy: { id: number } }) {
    if (isAdmin.value) return true
    return canUploadFinal.value && item.createdBy.id === myId.value
  }

  return {
    role,
    myId,
    isSuperAdmin,
    isAdmin,
    isCreator,
    isReviewer,
    canCreateScript,
    canReview,
    canManageLibrary,
    canManageFolder,
    canUploadFinal,
    canManageTeam,
    canDeleteScript,
    canDeleteFinal,
  }
}
