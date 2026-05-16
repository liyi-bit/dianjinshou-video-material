<script setup lang="ts">
/**
 * 团队管理 · V27 重制
 *
 * 对齐原型图 images/tdgl.png：
 *   - 表格布局：成员 / 角色 / 邮箱 / 操作
 *   - 单一「邀请成员」入口（直接新建账号 + 邮箱 + 密码）
 *   - 编辑弹窗合并：改角色 / 改备注 / 改密码 / 移除
 *   - 隐藏飞书同步按钮
 *
 * 端点：
 *   GET    /v1/team/members
 *   POST   /v1/team/members/create
 *   PUT    /v1/team/members/{id}/role
 *   PUT    /v1/team/members/{id}/password
 *   PUT    /v1/team/members/{id}/notes
 *   DELETE /v1/team/members/{id}
 */
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient, keepPreviousData } from '@tanstack/vue-query'
import {
  Search,
  UserPlus,
  ShieldAlert,
  Loader2,
  Crown,
  ChevronLeft,
  ChevronRight,
  Trash2,
  Eye,
  EyeOff,
  Users,
} from 'lucide-vue-next'
import {
  listTeamMembers,
  createTeamMember,
  updateTeamMemberRole,
  updateMemberPassword,
  updateMemberEmail,
  updateMemberNotes,
  removeTeamMember,
  searchOrgUsers,
  addTeamMember,
} from '@/api/team'
import type {
  TeamMemberDTO,
  TeamRole,
  AssignableTeamRole,
  ListTeamMembersQuery,
  CreateTeamMemberPayload,
  UserSearchItem,
} from '@/types/team'
import { ROLE_LABELS, ROLE_ORDER } from '@/types/team'
import { useWorkspaceStore } from '@/stores/workspace'
import { AppInput, AppSelect, AppDialog, AppTextarea } from '@/components/primitives'

// ===== 上下文 =====
const router = useRouter()
const workspace = useWorkspaceStore()
// TYPE-003:fallback 改为 'creator'(V32 后允许集合不再含 operator)
const myRole = computed<TeamRole>(() => workspace.current?.myRole ?? 'creator')
const iAmOrgAdmin = computed(() => myRole.value === 'org_admin')

// ===== 过滤 + 分页 =====
const filters = reactive<{ keyword: string; role: TeamRole | 'all'; page: number; size: number }>({
  keyword: '',
  role: 'all',
  page: 1,
  size: 20,
})

const debouncedKeyword = ref('')
let kwTimer: number | undefined
watch(
  () => filters.keyword,
  (val) => {
    if (kwTimer) window.clearTimeout(kwTimer)
    kwTimer = window.setTimeout(() => {
      debouncedKeyword.value = val.trim()
      filters.page = 1
    }, 300)
  },
)

const listQuery = computed<ListTeamMembersQuery>(() => {
  const q: ListTeamMembersQuery = { page: filters.page, size: filters.size }
  if (debouncedKeyword.value) q.keyword = debouncedKeyword.value
  if (filters.role !== 'all') q.role = filters.role as TeamRole
  return q
})

// ===== 拉列表 =====
const membersQ = useQuery({
  queryKey: ['team-members', listQuery],
  queryFn: async () => {
    const res = await listTeamMembers(listQuery.value)
    return res.data.data
  },
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403001 || code === 403003) return false
    return failureCount < 1
  },
  placeholderData: keepPreviousData,
})

const members = computed<TeamMemberDTO[]>(() => membersQ.data.value?.items ?? [])
const totalMembers = computed(() => membersQ.data.value?.total ?? 0)
const totalPages = computed(() => Math.max(1, Math.ceil(totalMembers.value / filters.size)))

const orgAdminCount = computed(
  () => members.value.filter((m) => m.role === 'org_admin').length,
)

// ===== 错误态 =====
const listErrorMessage = computed(() => {
  if (!membersQ.isError.value) return null
  const err = membersQ.error.value as { code?: number; message?: string } | null
  const code = err?.code ?? 0
  const map: Record<number, string> = {
    401002: '登录已过期，请重新登录',
    403001: '无权限查看团队列表',
    403003: '未选择工作区，请先切换工作区',
  }
  return map[code] ?? err?.message ?? '加载团队成员失败，请稍后重试'
})

function goBack() {
  router.push('/dashboard')
}

// ===== 错误文案 map =====
function mapBusinessError(err: unknown): string {
  const code = (err as { code?: number }).code
  const map: Record<number, string> = {
    400001: '参数有误，请检查输入',
    400009: '该用户已是团队成员',
    400010: '不能对自己执行该操作',
    400011: '不能修改自己的角色',
    400012: '需要组织管理员权限才能授予该角色',
    400013: '不能降级或移除最后一个组织管理员',
    400014: '工作区管理员不能移除组织管理员',
    400027: '该邮箱已被注册',
    401002: '登录已过期，请重新登录',
    403001: '无权限执行该操作',
    403003: '未选择工作区',
    404001: '用户不存在或已禁用',
    404007: '成员不存在或已被移除',
  }
  return map[code ?? 0] ?? (err instanceof Error ? err.message : '操作失败')
}

// ===== toast =====
const toast = ref<{ type: 'ok' | 'err'; msg: string } | null>(null)
let toastTimer: number | undefined
function showToast(type: 'ok' | 'err', msg: string) {
  toast.value = { type, msg }
  if (toastTimer) window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => (toast.value = null), 3000)
}

// ===== Mutations =====
const queryClient = useQueryClient()
function invalidateMembers() {
  queryClient.invalidateQueries({ queryKey: ['team-members'] })
}

const createMut = useMutation({
  mutationFn: (payload: CreateTeamMemberPayload) => createTeamMember(payload),
  onSuccess: () => {
    invalidateMembers()
    closeInviteDialog()
    showToast('ok', '✓ 成员已创建')
  },
  onError: (err) => {
    inviteError.value = mapBusinessError(err)
  },
})

const removeMut = useMutation({
  mutationFn: (userId: number) => removeTeamMember(userId),
  onSuccess: () => {
    invalidateMembers()
    closeEditDialog()
    removeConfirmOpen.value = false
    showToast('ok', '✓ 成员已移除')
  },
  onError: (err) => {
    editError.value = mapBusinessError(err)
  },
})

// ===== 邀请成员 Dialog =====
const inviteDialogOpen = ref(false)
const inviteTab = ref<'select' | 'create'>('select')

// — tab: 从组织成员选择 —
const selectKeyword = ref('')
const debouncedSelectKw = ref('')
const selectRole = ref<AssignableTeamRole>('creator')
const addingUserId = ref<number | null>(null)
let selectKwTimer: number | undefined

watch(selectKeyword, (val) => {
  if (selectKwTimer) window.clearTimeout(selectKwTimer)
  selectKwTimer = window.setTimeout(() => {
    debouncedSelectKw.value = val.trim()
  }, 300)
})

const searchQuery = useQuery({
  queryKey: ['org-users-search', debouncedSelectKw],
  queryFn: async () => {
    if (!debouncedSelectKw.value) return []
    const res = await searchOrgUsers(debouncedSelectKw.value)
    return res.data.data as UserSearchItem[]
  },
  enabled: computed(() => debouncedSelectKw.value.length > 0),
  staleTime: 10_000,
})

const searchResults = computed<UserSearchItem[]>(() => searchQuery.data.value ?? [])

const addMut = useMutation({
  mutationFn: (userId: number) => addTeamMember({ userId, role: selectRole.value }),
  onMutate: (userId) => { addingUserId.value = userId },
  onSuccess: () => {
    invalidateMembers()
    queryClient.invalidateQueries({ queryKey: ['org-users-search'] })
    showToast('ok', '✓ 成员已添加')
  },
  onError: (err) => {
    showToast('err', mapBusinessError(err))
  },
  onSettled: () => { addingUserId.value = null },
})

// — tab: 新建账号 —
const inviteError = ref<string | null>(null)
const invitePasswordVisible = ref(false)
const inviteForm = reactive<{
  email: string
  displayName: string
  password: string
  role: AssignableTeamRole
  notes: string
}>({
  email: '',
  displayName: '',
  password: '',
  role: 'creator',
  notes: '',
})

function openInviteDialog() {
  inviteTab.value = 'select'
  selectKeyword.value = ''
  debouncedSelectKw.value = ''
  selectRole.value = 'creator'
  inviteForm.email = ''
  inviteForm.displayName = ''
  inviteForm.password = ''
  inviteForm.role = 'creator'
  inviteForm.notes = ''
  inviteError.value = null
  invitePasswordVisible.value = false
  inviteDialogOpen.value = true
}

function closeInviteDialog() {
  inviteDialogOpen.value = false
}

function onSubmitInvite() {
  inviteError.value = null
  const email = inviteForm.email.trim()
  const displayName = inviteForm.displayName.trim()
  if (!email) return (inviteError.value = '请输入邮箱')
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return (inviteError.value = '邮箱格式不合法')
  if (displayName.length < 1) return (inviteError.value = '请输入显示名')
  if (inviteForm.password.length < 8) return (inviteError.value = '密码至少 8 位')
  const payload: CreateTeamMemberPayload = {
    email,
    displayName,
    password: inviteForm.password,
    role: inviteForm.role,
  }
  const notes = inviteForm.notes.trim()
  if (notes) payload.notes = notes
  createMut.mutate(payload)
}

const assignableRoleOptions: { label: string; value: AssignableTeamRole }[] = [
  { label: ROLE_LABELS.reviewer, value: 'reviewer' },
  { label: ROLE_LABELS.creator,  value: 'creator'  },
]

// ===== 编辑成员 Dialog（合并 角色+备注+密码+移除）=====
const editDialogOpen = ref(false)
const editError = ref<string | null>(null)
const editing = ref<TeamMemberDTO | null>(null)
const editForm = reactive<{
  role: TeamRole
  notes: string
  newPassword: string
  newEmail: string
}>({
  role: 'creator',
  notes: '',
  newPassword: '',
  newEmail: '',
})
const editPasswordVisible = ref(false)
const editSaving = ref(false)

function openEditDialog(member: TeamMemberDTO) {
  editing.value = member
  editForm.role = member.role
  editForm.notes = member.notes ?? ''
  editForm.newPassword = ''
  editForm.newEmail = ''
  editError.value = null
  editPasswordVisible.value = false
  editDialogOpen.value = true
}

function closeEditDialog() {
  editDialogOpen.value = false
  editing.value = null
}

const editableRoleOptions = computed(() => {
  return ROLE_ORDER
    .filter((r) => iAmOrgAdmin.value || r !== 'org_admin')
    .map((r) => ({ label: ROLE_LABELS[r], value: r }))
})

async function onSubmitEdit() {
  if (!editing.value) return
  editError.value = null

  const original = editing.value
  const tasks: Promise<unknown>[] = []

  // 角色变化
  if (editForm.role !== original.role) {
    if (original.isSelf) return (editError.value = '不能修改自己的角色')
    if (original.role === 'org_admin' && orgAdminCount.value <= 1 && editForm.role !== 'org_admin') {
      return (editError.value = '不能降级最后一个组织管理员')
    }
    tasks.push(updateTeamMemberRole(original.userId, { role: editForm.role }))
  }

  // 备注变化
  if ((editForm.notes ?? '') !== (original.notes ?? '')) {
    tasks.push(updateMemberNotes(original.userId, { notes: editForm.notes }))
  }

  // 密码变化（非空才改）
  if (editForm.newPassword) {
    if (editForm.newPassword.length < 8) {
      return (editError.value = '新密码至少 8 位')
    }
    if (original.isSelf) return (editError.value = '不能修改自己的密码')
    tasks.push(updateMemberPassword(original.userId, { newPassword: editForm.newPassword }))
  }

  // 邮箱变化（非空才改）
  const trimmedEmail = editForm.newEmail.trim().toLowerCase()
  if (trimmedEmail) {
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      return (editError.value = '新邮箱格式不合法')
    }
    if (trimmedEmail === original.email.toLowerCase()) {
      return (editError.value = '新邮箱与当前邮箱相同')
    }
    if (original.isSelf) return (editError.value = '不能修改自己的邮箱')
    tasks.push(updateMemberEmail(original.userId, { email: trimmedEmail }))
  }

  if (tasks.length === 0) {
    editError.value = '没有需要保存的修改'
    return
  }

  editSaving.value = true
  try {
    await Promise.all(tasks)
    invalidateMembers()
    closeEditDialog()
    showToast('ok', '✓ 修改已保存')
  } catch (err) {
    editError.value = mapBusinessError(err)
  } finally {
    editSaving.value = false
  }
}

// 移除二次确认
const removeConfirmOpen = ref(false)
function openRemoveConfirm() {
  if (!editing.value) return
  if (editing.value.isSelf) return (editError.value = '不能移除自己')
  if (editing.value.role === 'org_admin' && orgAdminCount.value <= 1) {
    return (editError.value = '不能移除最后一个组织管理员')
  }
  if (editing.value.role === 'org_admin' && !iAmOrgAdmin.value) {
    return (editError.value = '工作区管理员不能移除组织管理员')
  }
  removeConfirmOpen.value = true
}
function onConfirmRemove() {
  if (!editing.value) return
  removeMut.mutate(editing.value.userId)
}

// ===== 角色过滤器 =====
const roleFilterOptions: { label: string; value: TeamRole | 'all' }[] = [
  { label: '全部角色', value: 'all' },
  ...ROLE_ORDER.map((r) => ({ label: ROLE_LABELS[r], value: r })),
]

// ===== 工具 =====
function avatarInitial(name: string) {
  return name?.slice(0, 1) ?? '?'
}

// 按 displayName hash 分配头像色
const avatarPalette = [
  '#E89200', // orange
  '#8B5CF6', // purple
  '#2FA95A', // green
  '#5856D6', // indigo
  '#E11D74', // pink
  '#D4AF37', // gold
  '#FF6482', // coral
]
function avatarBg(name: string) {
  let h = 0
  for (let i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) >>> 0
  return avatarPalette[h % avatarPalette.length]
}

function roleBadgeClass(role: TeamRole) {
  return `tp-role-${role}`
}

function goPrevPage() {
  if (filters.page > 1) filters.page -= 1
}
function goNextPage() {
  if (filters.page < totalPages.value) filters.page += 1
}

function isEditDisabled(member: TeamMemberDTO) {
  if (member.isSelf) return true
  if (member.role === 'org_admin' && orgAdminCount.value <= 1 && !iAmOrgAdmin.value) return true
  return false
}
</script>

<template>
  <div class="tp">
    <!-- 页头 · 标题区 -->
    <header class="tp-hero">
      <h1 class="tp-title">团队管理</h1>
      <p class="tp-sub">成员管理 · 角色分配 · 权限配置</p>
    </header>

    <!-- 列表卡片 -->
    <section class="tp-card">
      <!-- 卡头：搜索 + 角色筛选 + 计数 + 邀请 -->
      <div class="tp-card-head">
        <div class="tp-card-toolbar">
          <div class="tp-toolbar-search">
            <AppInput
              v-model="filters.keyword"
              placeholder="搜索姓名 / 邮箱"
              size="md"
              clearable
            >
              <template #leading>
                <Search :size="14" :stroke-width="1.5" />
              </template>
            </AppInput>
          </div>
          <div class="tp-toolbar-role">
            <AppSelect v-model="filters.role" :options="roleFilterOptions" size="md" />
          </div>
        </div>
        <div class="tp-card-meta">
          <span class="tp-card-count">
            成员列表 <span class="tp-count-num">({{ totalMembers }}人)</span>
          </span>
          <button type="button" class="tp-invite-btn" @click="openInviteDialog">
            <UserPlus :size="14" :stroke-width="1.75" />
            邀请成员
          </button>
        </div>
      </div>

      <!-- 加载态 -->
      <div v-if="membersQ.isLoading.value" class="tp-state">
        <Loader2 :size="18" :stroke-width="1.5" class="tp-spin" />
        加载中…
      </div>

      <!-- 错误态 -->
      <div v-else-if="membersQ.isError.value" class="tp-error">
        <ShieldAlert :size="36" :stroke-width="1.5" class="tp-error-icon" />
        <div class="tp-error-title">无法加载团队成员</div>
        <div class="tp-error-msg">{{ listErrorMessage }}</div>
        <button type="button" class="btn-secondary btn-md" @click="goBack">返回仪表盘</button>
      </div>

      <!-- 空态 -->
      <div v-else-if="members.length === 0" class="tp-empty">
        <Users :size="40" :stroke-width="1.25" class="tp-empty-icon" />
        <div class="tp-empty-title">暂无团队成员</div>
        <div class="tp-empty-msg">
          {{
            debouncedKeyword || filters.role !== 'all'
              ? '未匹配到符合条件的成员，可清空筛选试试'
              : '点右上角「邀请成员」创建第一位成员'
          }}
        </div>
      </div>

      <!-- 表格 -->
      <div v-else class="tp-table">
        <div class="tp-row tp-row-head">
          <div>成员</div>
          <div>角色</div>
          <div>邮箱</div>
          <div class="tp-col-action">操作</div>
        </div>
        <div
          v-for="m in members"
          :key="m.id"
          class="tp-row tp-row-body"
        >
          <div class="tp-cell-member">
            <div class="tp-avatar" :style="{ backgroundColor: avatarBg(m.displayName) }">
              <img v-if="m.avatarUrl" :src="m.avatarUrl" :alt="m.displayName" />
              <span v-else>{{ avatarInitial(m.displayName) }}</span>
            </div>
            <div class="tp-member-text">
              <div class="tp-member-name">
                {{ m.displayName }}
                <span v-if="m.isSelf" class="tp-self-badge">我</span>
                <Crown
                  v-if="m.role === 'org_admin'"
                  :size="12"
                  :stroke-width="1.75"
                  class="tp-crown"
                />
              </div>
              <div v-if="m.notes" class="tp-member-notes" :title="m.notes">{{ m.notes }}</div>
            </div>
          </div>
          <div class="tp-cell-role">
            <span class="tp-role-badge" :class="roleBadgeClass(m.role)">
              {{ m.roleLabel }}
            </span>
          </div>
          <div class="tp-cell-email">{{ m.email }}</div>
          <div class="tp-cell-action">
            <button
              type="button"
              class="tp-edit-link"
              :disabled="isEditDisabled(m)"
              @click="openEditDialog(m)"
            >
              编辑
            </button>
          </div>
        </div>
      </div>

      <!-- 分页 -->
      <div v-if="totalPages > 1" class="tp-pager">
        <button
          type="button"
          class="tp-page-btn"
          :disabled="filters.page <= 1"
          @click="goPrevPage"
        >
          <ChevronLeft :size="14" :stroke-width="1.5" />
          上一页
        </button>
        <span class="tp-page-info">第 {{ filters.page }} / {{ totalPages }} 页</span>
        <button
          type="button"
          class="tp-page-btn"
          :disabled="filters.page >= totalPages"
          @click="goNextPage"
        >
          下一页
          <ChevronRight :size="14" :stroke-width="1.5" />
        </button>
      </div>
    </section>

    <!-- toast -->
    <div v-if="toast" class="tp-toast" :class="`tp-toast-${toast.type}`">
      {{ toast.msg }}
    </div>

    <!-- 添加成员 Dialog -->
    <AppDialog
      :open="inviteDialogOpen"
      title="添加成员"
      size="md"
      @update:open="(v) => (inviteDialogOpen = v)"
    >
      <!-- tab 切换 -->
      <div class="tp-invite-tabs">
        <button
          type="button"
          class="tp-invite-tab"
          :class="{ 'is-active': inviteTab === 'select' }"
          @click="inviteTab = 'select'"
        >
          从组织成员中选择
        </button>
        <button
          type="button"
          class="tp-invite-tab"
          :class="{ 'is-active': inviteTab === 'create' }"
          @click="inviteTab = 'create'"
        >
          新建账号
        </button>
      </div>

      <!-- tab: 从组织成员选择 -->
      <div v-if="inviteTab === 'select'" class="tp-select-panel">
        <AppInput
          v-model="selectKeyword"
          placeholder="搜索姓名 / 邮箱 / 用户ID"
          autocomplete="off"
        >
          <template #leading>
            <Search :size="14" :stroke-width="1.5" />
          </template>
        </AppInput>

        <!-- 角色选择 -->
        <div class="tp-select-role-row">
          <span class="tp-select-role-label">加入角色</span>
          <AppSelect v-model="selectRole" :options="assignableRoleOptions" size="md" />
        </div>

        <!-- 结果列表 -->
        <div class="tp-search-results">
          <!-- 未输入提示 -->
          <div v-if="!debouncedSelectKw" class="tp-search-hint">
            输入关键词搜索同组织的成员
          </div>
          <!-- 搜索中 -->
          <div v-else-if="searchQuery.isLoading.value" class="tp-search-hint">
            <Loader2 :size="14" :stroke-width="1.5" class="tp-spin" />
            搜索中…
          </div>
          <!-- 无结果 -->
          <div v-else-if="searchResults.length === 0" class="tp-search-hint">
            未找到匹配的成员
          </div>
          <!-- 结果项 -->
          <div
            v-for="u in searchResults"
            :key="u.id"
            class="tp-search-item"
            :class="{ 'is-member': u.alreadyMember }"
          >
            <div class="tp-avatar" :style="{ backgroundColor: avatarBg(u.displayName) }">
              <img v-if="u.avatarUrl" :src="u.avatarUrl" :alt="u.displayName" />
              <span v-else>{{ avatarInitial(u.displayName) }}</span>
            </div>
            <div class="tp-search-item-text">
              <div class="tp-search-item-name">{{ u.displayName }}</div>
              <div class="tp-search-item-email">{{ u.email }}</div>
            </div>
            <div class="tp-search-item-action">
              <span v-if="u.alreadyMember" class="tp-already-badge">已在此工作区</span>
              <button
                v-else
                type="button"
                class="tp-add-btn"
                :disabled="addingUserId === u.id"
                @click="addMut.mutate(u.id)"
              >
                <Loader2 v-if="addingUserId === u.id" :size="12" :stroke-width="1.5" class="tp-spin" />
                <span v-else>+ 添加</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      <!-- tab: 新建账号 -->
      <div v-else class="tp-form">
        <AppInput
          v-model="inviteForm.email"
          label="邮箱"
          type="email"
          placeholder="user@company.com"
          required
          autocomplete="off"
        />
        <AppInput
          v-model="inviteForm.displayName"
          label="显示名"
          placeholder="例如：张三"
          required
          autocomplete="off"
        />
        <div class="tp-form-field">
          <div class="tp-form-label">初始密码 <span class="tp-req">*</span></div>
          <div class="tp-password-wrap">
            <AppInput
              v-model="inviteForm.password"
              :type="invitePasswordVisible ? 'text' : 'password'"
              placeholder="至少 8 位"
              autocomplete="new-password"
            />
            <button
              type="button"
              class="tp-password-toggle"
              @click="invitePasswordVisible = !invitePasswordVisible"
            >
              <Eye v-if="!invitePasswordVisible" :size="14" :stroke-width="1.5" />
              <EyeOff v-else :size="14" :stroke-width="1.5" />
            </button>
          </div>
        </div>
        <div class="tp-form-field">
          <div class="tp-form-label">角色</div>
          <AppSelect v-model="inviteForm.role" :options="assignableRoleOptions" size="md" />
        </div>
        <div class="tp-form-field">
          <div class="tp-form-label">备注（可选）</div>
          <AppTextarea
            v-model="inviteForm.notes"
            placeholder="团队内部使用的备注信息，500 字以内"
            :rows="3"
            :maxlength="500"
          />
        </div>
        <div v-if="inviteError" class="tp-form-error">{{ inviteError }}</div>
      </div>

      <template #footer>
        <button type="button" class="btn-secondary btn-md" @click="closeInviteDialog">关闭</button>
        <button
          v-if="inviteTab === 'create'"
          type="button"
          class="btn-primary btn-md"
          :disabled="createMut.isPending.value"
          @click="onSubmitInvite"
        >
          {{ createMut.isPending.value ? '创建中…' : '创建并邀请' }}
        </button>
      </template>
    </AppDialog>

    <!-- 编辑成员 Dialog -->
    <AppDialog
      :open="editDialogOpen"
      title="编辑成员"
      size="md"
      @update:open="(v) => (editDialogOpen = v)"
    >
      <div v-if="editing" class="tp-form">
        <div class="tp-edit-target">
          <div class="tp-avatar tp-avatar-lg" :style="{ backgroundColor: avatarBg(editing.displayName) }">
            <img v-if="editing.avatarUrl" :src="editing.avatarUrl" :alt="editing.displayName" />
            <span v-else>{{ avatarInitial(editing.displayName) }}</span>
          </div>
          <div class="tp-edit-target-text">
            <div class="tp-edit-target-name">{{ editing.displayName }}</div>
            <div class="tp-edit-target-sub">{{ editing.email }}</div>
          </div>
        </div>

        <div class="tp-form-field">
          <div class="tp-form-label">角色</div>
          <AppSelect v-model="editForm.role" :options="editableRoleOptions" size="md" />
          <div v-if="!iAmOrgAdmin" class="tp-form-hint">
            你当前不是组织管理员，无法授予组织管理员角色
          </div>
        </div>

        <div class="tp-form-field">
          <div class="tp-form-label">备注</div>
          <AppTextarea
            v-model="editForm.notes"
            placeholder="团队内部使用的备注信息，500 字以内"
            :rows="3"
            :maxlength="500"
          />
        </div>

        <div class="tp-form-field">
          <div class="tp-form-label">重置密码</div>
          <div class="tp-password-wrap">
            <AppInput
              v-model="editForm.newPassword"
              :type="editPasswordVisible ? 'text' : 'password'"
              placeholder="留空则不修改（至少 8 位）"
              autocomplete="new-password"
            />
            <button
              type="button"
              class="tp-password-toggle"
              @click="editPasswordVisible = !editPasswordVisible"
            >
              <Eye v-if="!editPasswordVisible" :size="14" :stroke-width="1.5" />
              <EyeOff v-else :size="14" :stroke-width="1.5" />
            </button>
          </div>
          <div class="tp-form-hint">留空代表不修改密码</div>
        </div>

        <div class="tp-form-field">
          <div class="tp-form-label">修改邮箱</div>
          <AppInput
            v-model="editForm.newEmail"
            type="email"
            :placeholder="editing?.email ? `留空则不修改（当前:${editing.email}）` : '留空则不修改'"
            autocomplete="off"
          />
          <div class="tp-form-hint">留空代表不修改邮箱</div>
        </div>

        <div v-if="editError" class="tp-form-error">{{ editError }}</div>
      </div>

      <template #footer>
        <button
          type="button"
          class="tp-remove-link"
          :disabled="editing?.isSelf || removeMut.isPending.value"
          @click="openRemoveConfirm"
        >
          <Trash2 :size="13" :stroke-width="1.5" />
          移除成员
        </button>
        <div class="tp-footer-spacer" />
        <button type="button" class="btn-secondary btn-md" @click="closeEditDialog">取消</button>
        <button
          type="button"
          class="btn-primary btn-md"
          :disabled="editSaving"
          @click="onSubmitEdit"
        >
          {{ editSaving ? '保存中…' : '保存修改' }}
        </button>
      </template>
    </AppDialog>

    <!-- 移除确认 Dialog -->
    <AppDialog
      :open="removeConfirmOpen"
      title="移除成员"
      description="移除后该成员将立即失去当前工作区的访问权限"
      size="sm"
      @update:open="(v) => (removeConfirmOpen = v)"
    >
      <div v-if="editing" class="tp-remove-msg">
        确定要从当前工作区移除 <strong>{{ editing.displayName }}</strong> 吗？
      </div>
      <template #footer>
        <button type="button" class="btn-secondary btn-md" @click="removeConfirmOpen = false">
          取消
        </button>
        <button
          type="button"
          class="btn-danger btn-md"
          :disabled="removeMut.isPending.value"
          @click="onConfirmRemove"
        >
          <Trash2 :size="14" :stroke-width="1.5" />
          {{ removeMut.isPending.value ? '移除中…' : '确认移除' }}
        </button>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.tp {
  display: flex;
  flex-direction: column;
  gap: var(--s-5);
}

/* ========== Hero ========== */
.tp-hero {
  padding: var(--s-2) 0 var(--s-1);
}

.tp-title {
  font-size: var(--fs-28);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.025em;
  line-height: 1.15;
  margin: 0;
}

.tp-sub {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: var(--s-1);
}

/* ========== 列表卡 ========== */
.tp-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-1);
  overflow: hidden;
}

.tp-card-head {
  padding: var(--s-5) var(--s-6) var(--s-3);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.tp-card-toolbar {
  display: flex;
  gap: var(--s-3);
}

.tp-toolbar-search {
  flex: 1;
  min-width: 0;
  max-width: 320px;
}

.tp-toolbar-role {
  width: 160px;
  flex-shrink: 0;
}

.tp-card-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
}

.tp-card-count {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.tp-count-num {
  font-weight: 500;
  color: var(--c-text-2);
  font-variant-numeric: tabular-nums;
}

.tp-invite-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-4);
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-13);
  font-weight: 500;
  border: none;
  border-radius: var(--r-md);
  cursor: pointer;
  font-family: inherit;
  transition: background var(--dur-fast);
}

.tp-invite-btn:hover {
  background: var(--c-primary-hover);
}

/* ========== 表格 ========== */
.tp-table {
  padding: 0 var(--s-6) var(--s-5);
}

.tp-row {
  display: grid;
  grid-template-columns: minmax(260px, 1.6fr) 140px minmax(200px, 1.2fr) 80px;
  align-items: center;
  gap: var(--s-4);
  padding: 0 var(--s-4);
}

.tp-row-head {
  height: 44px;
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-3);
  letter-spacing: 0.02em;
}

.tp-row-body {
  min-height: 64px;
  border-bottom: 1px solid var(--c-border);
  transition: background var(--dur-fast);
}

.tp-row-body:hover {
  background: var(--c-surface-2);
}

.tp-row-body:last-child {
  border-bottom: none;
}

/* 成员列 */
.tp-cell-member {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  min-width: 0;
}

.tp-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: var(--fs-14);
  font-weight: 600;
  flex-shrink: 0;
  overflow: hidden;
}

.tp-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.tp-avatar-lg {
  width: 48px;
  height: 48px;
  font-size: var(--fs-17);
}

.tp-member-text {
  min-width: 0;
  display: grid;
  gap: 2px;
}

.tp-member-name {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-14);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tp-self-badge {
  padding: 1px 6px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: var(--fs-11);
  font-weight: 500;
  border-radius: 999px;
}

.tp-crown {
  color: var(--c-warning);
  flex-shrink: 0;
}

.tp-member-notes {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 280px;
}

/* 角色列 */
.tp-cell-role {
  min-width: 0;
}

.tp-role-badge {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: var(--fs-12);
  font-weight: 500;
  letter-spacing: 0.01em;
}

/* TYPE-003:V32 后角色收敛到 org_admin/creator/reviewer 三类,
   旧 ws_admin/editor/operator 样式已删除。 */
.tp-role-org_admin {
  background: #FFF4E5;
  color: #CC6A00;
}

.tp-role-creator {
  background: #F3E8FF;
  color: #7A2FBF;
}

.tp-role-reviewer {
  background: #FFF0F2;
  color: #CC0F33;
}

/* 邮箱列 */
.tp-cell-email {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-variant-numeric: tabular-nums;
}

/* 操作列 */
.tp-col-action {
  text-align: right;
}

.tp-cell-action {
  text-align: right;
}

.tp-edit-link {
  appearance: none;
  background: none;
  border: none;
  color: var(--c-primary);
  font-size: var(--fs-13);
  font-family: inherit;
  cursor: pointer;
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  transition: background var(--dur-fast), color var(--dur-fast);
}

.tp-edit-link:hover:not(:disabled) {
  background: var(--c-primary-bg);
}

.tp-edit-link:disabled {
  color: var(--c-text-3);
  cursor: not-allowed;
}

/* ========== 状态 ========== */
.tp-state {
  padding: var(--s-12);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.tp-spin {
  animation: tp-spin 0.8s linear infinite;
}

@keyframes tp-spin {
  to { transform: rotate(360deg); }
}

.tp-error,
.tp-empty {
  padding: var(--s-12) var(--s-8);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  text-align: center;
}

.tp-error-icon {
  color: var(--c-warning);
  margin-bottom: var(--s-2);
}

.tp-empty-icon {
  color: var(--c-text-3);
  margin-bottom: var(--s-2);
}

.tp-error-title,
.tp-empty-title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
}

.tp-error-msg,
.tp-empty-msg {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  max-width: 360px;
}

/* ========== 分页 ========== */
.tp-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-3);
  padding: var(--s-4) var(--s-6) var(--s-5);
  border-top: 1px solid var(--c-border);
}

.tp-page-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-3);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  color: var(--c-text-2);
  font-size: var(--fs-13);
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
}

.tp-page-btn:hover:not(:disabled) {
  border-color: var(--c-primary);
  color: var(--c-primary);
}

.tp-page-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.tp-page-info {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

/* ========== 表单 Dialog ========== */
.tp-form {
  display: grid;
  gap: var(--s-4);
}

.tp-form-field {
  display: grid;
  gap: var(--s-1);
}

.tp-form-label {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
}

.tp-req {
  color: var(--c-danger);
  margin-left: 2px;
}

.tp-form-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.tp-form-error {
  padding: var(--s-2) var(--s-3);
  background: var(--c-danger-bg);
  color: var(--c-danger);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  border-left: 3px solid var(--c-danger);
}

.tp-password-wrap {
  position: relative;
}

.tp-password-toggle {
  position: absolute;
  right: var(--s-2);
  top: 50%;
  transform: translateY(-50%);
  background: none;
  border: none;
  color: var(--c-text-3);
  cursor: pointer;
  padding: var(--s-1);
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--r-sm);
}

.tp-password-toggle:hover {
  color: var(--c-text);
}

/* 编辑弹窗头部（成员预览） */
.tp-edit-target {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-3);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
}

.tp-edit-target-text {
  min-width: 0;
}

.tp-edit-target-name {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
}

.tp-edit-target-sub {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-top: 2px;
}

/* 移除链接按钮（footer 左） */
.tp-remove-link {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  background: none;
  border: none;
  color: var(--c-danger);
  font-size: var(--fs-13);
  font-family: inherit;
  cursor: pointer;
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  transition: background var(--dur-fast);
}

.tp-remove-link:hover:not(:disabled) {
  background: var(--c-danger-bg);
}

.tp-remove-link:disabled {
  color: var(--c-text-3);
  cursor: not-allowed;
}

.tp-footer-spacer {
  flex: 1;
}

/* 移除确认 */
.tp-remove-msg {
  font-size: var(--fs-14);
  color: var(--c-text);
  line-height: 1.6;
}

/* ========== Toast ========== */
.tp-toast {
  position: fixed;
  bottom: var(--s-8);
  right: var(--s-8);
  padding: var(--s-3) var(--s-4);
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  box-shadow: var(--sh-3);
  z-index: 1000;
  animation: tp-toast-in 0.2s var(--ease-default);
}

.tp-toast-ok {
  background: var(--c-success);
  color: #fff;
}

.tp-toast-err {
  background: var(--c-danger);
  color: #fff;
}

@keyframes tp-toast-in {
  from { opacity: 0; transform: translateY(8px); }
  to   { opacity: 1; transform: translateY(0); }
}
/* ========== 添加成员 Dialog · tab 切换 ========== */
.tp-invite-tabs {
  display: flex;
  gap: 0;
  border-bottom: 1px solid var(--c-border);
  margin: 0 0 var(--s-4);
}

.tp-invite-tab {
  padding: var(--s-2) var(--s-4);
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text-2);
  background: none;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
  font-family: inherit;
  transition: color var(--dur-fast), border-color var(--dur-fast);
  margin-bottom: -1px;
}

.tp-invite-tab:hover {
  color: var(--c-text);
}

.tp-invite-tab.is-active {
  color: var(--c-primary);
  border-bottom-color: var(--c-primary);
}

/* ========== select panel ========== */
.tp-select-panel {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.tp-select-role-row {
  display: flex;
  align-items: center;
  gap: var(--s-3);
}

.tp-select-role-label {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  white-space: nowrap;
}

.tp-search-results {
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  min-height: 120px;
  max-height: 280px;
  overflow-y: auto;
}

.tp-search-hint {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  height: 120px;
  font-size: var(--fs-13);
  color: var(--c-text-3);
}

.tp-search-item {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-3) var(--s-4);
  border-bottom: 1px solid var(--c-border);
  transition: background var(--dur-fast);
}

.tp-search-item:last-child {
  border-bottom: none;
}

.tp-search-item:not(.is-member):hover {
  background: var(--c-surface-2);
}

.tp-search-item.is-member {
  opacity: 0.55;
}

.tp-search-item-text {
  flex: 1;
  min-width: 0;
}

.tp-search-item-name {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tp-search-item-email {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tp-search-item-action {
  flex-shrink: 0;
}

.tp-already-badge {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

.tp-add-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 52px;
  padding: 4px 10px;
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-primary);
  background: var(--c-primary-bg);
  border: 1px solid var(--c-primary-bg);
  border-radius: var(--r-md);
  cursor: pointer;
  font-family: inherit;
  transition: background var(--dur-fast);
}

.tp-add-btn:hover:not(:disabled) {
  background: color-mix(in srgb, var(--c-primary) 15%, transparent);
}

.tp-add-btn:disabled {
  opacity: 0.6;
  cursor: default;
}
</style>
