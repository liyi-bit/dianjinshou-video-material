<script setup lang="ts">
/**
 * 权限配置页 · /settings/permissions
 * 只读展示 3 角色 × 22 权限矩阵，数据来自 GET /v1/settings/role-permissions。
 * 当前登录角色列高亮。
 */
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { CheckCircle2, MinusCircle } from 'lucide-vue-next'
import { getRolePermissions } from '@/api/settings'
import { useRole } from '@/composables/useRole'

const { role: myRole } = useRole()

const { data, isPending, isError } = useQuery({
  queryKey: ['role-permissions'],
  queryFn:  () => getRolePermissions().then((r) => r.data.data),
  staleTime: 5 * 60 * 1000,
})

const ROLE_LABELS: Record<string, string> = {
  org_admin: '组织管理员',
  creator:   '创作者',
  reviewer:  '审核员',
}

// 按 group 分组，保持顺序
const groups = computed(() => {
  if (!data.value) return []
  const map = new Map<string, typeof data.value.permissions>()
  for (const p of data.value.permissions) {
    if (!map.has(p.group)) map.set(p.group, [])
    map.get(p.group)!.push(p)
  }
  return Array.from(map.entries()).map(([group, items]) => ({ group, items }))
})

function hasPermission(role: string, code: string) {
  return data.value?.matrix[role]?.includes(code) ?? false
}
</script>

<template>
  <div class="pp">
    <div class="pp-head">
      <h2 class="pp-title">权限配置</h2>
      <p class="pp-desc">各角色的功能权限一览。高亮列为当前登录角色。</p>
    </div>

    <div v-if="isPending" class="pp-loading">加载中…</div>
    <div v-else-if="isError" class="pp-error">加载失败，请刷新重试。</div>

    <template v-else-if="data">
      <div class="pp-table-wrap">
        <table class="pp-table">
          <thead>
            <tr>
              <th class="pp-th-group">权限分组</th>
              <th class="pp-th-perm">权限说明</th>
              <th
                v-for="r in data.roles"
                :key="r"
                class="pp-th-role"
                :class="{ 'is-mine': r === myRole }"
              >
                {{ ROLE_LABELS[r] ?? r }}
              </th>
            </tr>
          </thead>
          <tbody>
            <template v-for="g in groups" :key="g.group">
              <tr v-for="(perm, idx) in g.items" :key="perm.code" class="pp-row">
                <td v-if="idx === 0" :rowspan="g.items.length" class="pp-td-group">
                  {{ g.group }}
                </td>
                <td class="pp-td-perm">{{ perm.label }}</td>
                <td
                  v-for="r in data.roles"
                  :key="r"
                  class="pp-td-check"
                  :class="{ 'is-mine': r === myRole }"
                >
                  <CheckCircle2
                    v-if="hasPermission(r, perm.code)"
                    :size="16"
                    :stroke-width="1.5"
                    class="pp-icon-yes"
                  />
                  <MinusCircle
                    v-else
                    :size="16"
                    :stroke-width="1.5"
                    class="pp-icon-no"
                  />
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>

<style scoped>
.pp {
  display: flex;
  flex-direction: column;
  gap: var(--s-5);
}

.pp-head {
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}

.pp-title {
  font-size: var(--fs-22);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.02em;
  margin: 0;
}

.pp-desc {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin: 0;
}

.pp-loading,
.pp-error {
  font-size: var(--fs-13);
  color: var(--c-text-3);
  padding: var(--s-8) 0;
  text-align: center;
}

.pp-table-wrap {
  overflow-x: auto;
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  background: var(--c-surface);
}

.pp-table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--fs-13);
}

.pp-table thead tr {
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
}

.pp-th-group,
.pp-th-perm,
.pp-th-role {
  padding: var(--s-3) var(--s-4);
  text-align: left;
  font-weight: 600;
  color: var(--c-text-2);
  font-size: var(--fs-12);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  white-space: nowrap;
}

.pp-th-role {
  text-align: center;
  min-width: 100px;
}

.pp-th-role.is-mine {
  color: var(--c-primary);
  background: var(--c-primary-bg);
}

.pp-row {
  border-bottom: 1px solid var(--c-border);
}

.pp-row:last-child {
  border-bottom: none;
}

.pp-td-group {
  padding: var(--s-3) var(--s-4);
  font-weight: 600;
  font-size: var(--fs-12);
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  vertical-align: top;
  white-space: nowrap;
  border-right: 1px solid var(--c-border);
  background: var(--c-surface-2);
}

.pp-td-perm {
  padding: var(--s-3) var(--s-4);
  color: var(--c-text);
  white-space: nowrap;
}

.pp-td-check {
  padding: var(--s-3) var(--s-4);
  text-align: center;
}

.pp-td-check.is-mine {
  background: color-mix(in srgb, var(--c-primary-bg) 50%, transparent);
}

.pp-icon-yes {
  color: var(--c-success);
  display: inline-block;
}

.pp-icon-no {
  color: var(--c-border-2);
  display: inline-block;
}
</style>
