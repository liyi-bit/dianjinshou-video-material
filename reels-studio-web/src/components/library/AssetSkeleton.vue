<script setup lang="ts">
defineProps<{
  variant: 'grid' | 'waterfall' | 'list'
  count?: number
}>()
</script>

<template>
  <div v-if="variant === 'grid'" class="sk-grid">
    <div v-for="i in (count ?? 12)" :key="i" class="sk-card">
      <div class="sk-thumb sk-pulse" />
      <div class="sk-line sk-line-1 sk-pulse" />
      <div class="sk-line sk-line-2 sk-pulse" />
    </div>
  </div>

  <div v-else-if="variant === 'waterfall'" class="sk-wf">
    <div
      v-for="(h, i) in [180, 240, 200, 260, 190, 230, 210, 250]"
      :key="i"
      class="sk-card"
    >
      <div class="sk-thumb sk-pulse" :style="{ aspectRatio: 'auto', height: h + 'px' }" />
      <div class="sk-line sk-line-1 sk-pulse" />
      <div class="sk-line sk-line-2 sk-pulse" />
    </div>
  </div>

  <div v-else class="sk-list">
    <div v-for="i in (count ?? 10)" :key="i" class="sk-row">
      <div class="sk-check sk-pulse" />
      <div class="sk-row-thumb sk-pulse" />
      <div class="sk-row-text">
        <div class="sk-line sk-line-1 sk-pulse" />
        <div class="sk-line sk-line-2 sk-pulse" />
      </div>
      <div class="sk-line sk-line-3 sk-pulse" />
    </div>
  </div>
</template>

<style scoped>
.sk-pulse {
  background: linear-gradient(
    90deg,
    var(--c-surface-2) 0%,
    #EFEFF2 50%,
    var(--c-surface-2) 100%
  );
  background-size: 200% 100%;
  animation: sk-shimmer 1.4s ease-in-out infinite;
  border-radius: var(--r-sm);
}

@keyframes sk-shimmer {
  0%   { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ---------- grid ---------- */
.sk-grid {
  display: grid;
  gap: var(--s-3);
  grid-template-columns: repeat(auto-fill, minmax(168px, 1fr));
}

.sk-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 0;
  overflow: hidden;
}

.sk-thumb {
  aspect-ratio: 9 / 12;
  width: 100%;
  border-radius: 0;
}

.sk-line {
  height: 10px;
  margin: var(--s-2) var(--s-3);
}

.sk-line-1 { width: 70%; }
.sk-line-2 { width: 40%; margin-top: 0; margin-bottom: var(--s-3); }
.sk-line-3 { width: 80px; }

/* ---------- waterfall ---------- */
.sk-wf {
  column-count: 4;
  column-gap: var(--s-4);
}
.sk-wf .sk-card {
  margin-bottom: var(--s-4);
  break-inside: avoid;
}
@media (max-width: 1280px) { .sk-wf { column-count: 3; } }
@media (max-width: 900px)  { .sk-wf { column-count: 2; } }

/* ---------- list ---------- */
.sk-list {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-2) 0;
}

.sk-row {
  display: grid;
  grid-template-columns: 40px 64px 1fr 140px;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-4);
  height: 64px;
}

.sk-check {
  width: 16px;
  height: 16px;
  border-radius: 4px;
}

.sk-row-thumb {
  width: 48px;
  height: 48px;
  border-radius: var(--r-sm);
}

.sk-row-text {
  min-width: 0;
}
</style>
