<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Hammer } from 'lucide-vue-next'

const route = useRoute()

const pageMap: Record<string, { title: string; sprint: string }> = {
  '/script':    { title: '脚本',   sprint: 'M2-Sprint1' },
  '/review':    { title: '审片',   sprint: 'M2-Sprint2' },
  '/finals':    { title: '成品',   sprint: 'M2-Sprint2' },
  '/publish':   { title: '分发',   sprint: 'M4' },
  '/analytics': { title: '数据',   sprint: 'M4' },
}

const meta = computed(() => pageMap[route.path] ?? { title: '模块', sprint: '后续 Sprint' })
</script>

<template>
  <div class="cs-shell">
    <div class="cs-card">
      <div class="cs-icon">
        <Hammer :size="28" :stroke-width="1.5" />
      </div>
      <h2 class="cs-title">{{ meta.title }} · 开发中</h2>
      <p class="cs-sub">本模块计划在 <strong>{{ meta.sprint }}</strong> 上线。</p>
      <p class="cs-foot">M1-Sprint2 · 当前焦点是素材库与上传链路</p>
    </div>
  </div>
</template>

<style scoped>
.cs-shell {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: calc(100vh - 200px);
  padding: var(--s-8);
}

.cs-card {
  width: 480px;
  max-width: 100%;
  background: var(--c-surface);
  border-radius: var(--r-xl);
  box-shadow: var(--sh-3);
  padding: var(--s-12) var(--s-8);
  text-align: center;
  display: grid;
  gap: var(--s-3);
  justify-items: center;
}

.cs-icon {
  width: 64px;
  height: 64px;
  border-radius: var(--r-lg);
  background: linear-gradient(135deg, var(--c-primary), var(--c-info));
  color: white;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--sh-logo-glow);
  margin-bottom: var(--s-3);
}

.cs-title {
  font-size: var(--fs-22);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.cs-sub {
  font-size: var(--fs-14);
  color: var(--c-text-2);
}

.cs-sub strong {
  color: var(--c-primary);
  font-weight: 600;
}

.cs-foot {
  margin-top: var(--s-4);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}
</style>
