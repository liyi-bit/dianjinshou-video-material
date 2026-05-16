import axios, { AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'

export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

export interface PageData<T> {
  items: T[]
  total: number
  page: number
  pageSize: number
}

export type ApiPageResult<T> = ApiResult<PageData<T>>

/**
 * 后端业务错误统一形态(M1-020 P2 nit 修复 · qa→fe handoff 2026-04-11)
 *
 * Why:axios 默认 reject 是 AxiosError,response interceptor wrap 成 plain Error 会丢失
 * `response.data.code` 字段,导致业务代码 `err.response.data.code` 始终 undefined,所有
 * 错误码分支变成死代码。
 *
 * How to apply:业务代码 catch 块统一用 `(err as BackendError).code` 读 6 位错误码,
 * 不要再尝试从 `err.response.data.code` 读(已被 wrap)。
 */
export interface BackendError extends Error {
  /** 6 位业务错误码,见 ErrorCode.java + collab/api-contracts/_index.md F6 规范 */
  code?: number
  /** 后端原始 ApiResult 响应体(便于业务读 message / data) */
  payload?: ApiResult<unknown>
}

function makeBackendError(message: string, code: number | undefined, payload: ApiResult<unknown> | undefined): BackendError {
  const e = new Error(message) as BackendError
  e.code = code
  e.payload = payload
  return e
}

const http: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api',
  timeout: 15000,
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = localStorage.getItem('sa-token')
  if (token) {
    config.headers.set('satoken', token)
  }
  const workspaceId = localStorage.getItem('workspace-id')
  if (workspaceId) {
    config.headers.set('X-Workspace-Id', workspaceId)
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResult<unknown>
    if (body && typeof body === 'object' && 'code' in body && body.code !== 0) {
      // HTTP 200 但 body.code !== 0(业务错误)→ 也走 BackendError 路径,挂 code + payload
      return Promise.reject(makeBackendError(body.message || 'Request failed', body.code as number, body))
    }
    return response
  },
  (error: AxiosError<ApiResult<unknown>>) => {
    const payload = error.response?.data
    const backendMessage = payload?.message
    const code = payload?.code

    // FE-003:401002 业务码 = 后端业务包装的"已登录但 token 失效"
    //         status 401   = 网关层/sa-token 直接 reject(无 body 或 body 没 code)
    //         两者都要清会话 + 跳登录,否则用户卡死在错误页只能手清缓存
    // 例外:401001 = 用户名密码错(login 表单错误)、当前在 /login 页 → 不跳
    const isExpired = code === 401002
        || (error.response?.status === 401 && code !== 401001)
    if (isExpired) {
      // FE-004:除清 storage 外,广播事件让 Pinia auth store 同步重置 reactive refs,
      // 避免 location.href 切换前的残留 isAuthenticated=true 状态导致守卫误放行
      localStorage.removeItem('sa-token')
      localStorage.removeItem('workspace-id')
      localStorage.removeItem('reels-user')
      localStorage.removeItem('reels-workspaces')
      window.dispatchEvent(new CustomEvent('auth:session-expired'))

      const onLoginPage = window.location.pathname.startsWith('/login')
      if (!onLoginPage) {
        const current = window.location.pathname + window.location.search
        window.location.href = `/login?redirect_uri=${encodeURIComponent(current)}`
      }
    }

    return Promise.reject(makeBackendError(backendMessage || error.message || '请求失败', code, payload))
  }
)

export default http
