import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import * as authApi from '@/api/auth'
import type { UserDTO, WorkspaceDTO } from '@/types/auth'

const USER_STORAGE_KEY = 'reels-user'
const WORKSPACES_STORAGE_KEY = 'reels-workspaces'

function loadJson<T>(key: string): T | null {
  try {
    const raw = localStorage.getItem(key)
    return raw ? (JSON.parse(raw) as T) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(localStorage.getItem('sa-token'))
  const user = ref<UserDTO | null>(loadJson<UserDTO>(USER_STORAGE_KEY))
  const workspaces = ref<WorkspaceDTO[]>(loadJson<WorkspaceDTO[]>(WORKSPACES_STORAGE_KEY) ?? [])

  const isAuthenticated = computed(() => !!token.value)

  // FE-004:http 拦截器在 401 时清完 localStorage 后广播本事件,
  // 这里同步重置 reactive refs,避免 window.location.href 切换前
  // isAuthenticated 仍返 true 让路由守卫误放行(短暂"幽灵已登录")。
  if (typeof window !== 'undefined') {
    window.addEventListener('auth:session-expired', () => {
      token.value = null
      user.value = null
      workspaces.value = []
    })
  }

  function persistUser(next: UserDTO | null) {
    user.value = next
    if (next) localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(next))
    else localStorage.removeItem(USER_STORAGE_KEY)
  }

  function persistWorkspaces(next: WorkspaceDTO[]) {
    workspaces.value = next
    localStorage.setItem(WORKSPACES_STORAGE_KEY, JSON.stringify(next))
  }

  function setToken(next: string | null) {
    token.value = next
    if (next) localStorage.setItem('sa-token', next)
    else localStorage.removeItem('sa-token')
  }

  async function login(payload: {
    email: string
    password: string
    code?: string
    rememberMe?: boolean
    redirectUri?: string
  }) {
    const res = await authApi.login(payload)
    const data = res.data.data
    setToken(data.token)
    persistUser(data.user)
    persistWorkspaces(data.workspaces)
    return data
  }

  async function switchTo(workspaceId: number) {
    const res = await authApi.switchWorkspace(workspaceId)
    const data = res.data.data
    setToken(data.token)
    return data.workspace
  }

  async function refreshWorkspaces() {
    const res = await authApi.listWorkspaces()
    persistWorkspaces(res.data.data)
  }

  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // ignore — still clear local state
    } finally {
      setToken(null)
      persistUser(null)
      persistWorkspaces([])
      localStorage.removeItem('workspace-id')
    }
  }

  return {
    token,
    user,
    workspaces,
    isAuthenticated,
    login,
    logout,
    switchTo,
    refreshWorkspaces,
  }
})
