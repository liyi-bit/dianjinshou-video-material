<script setup lang="ts">
import { computed } from 'vue'
import MarkdownIt from 'markdown-it'

const props = defineProps<{
  content: string
}>()

const md = new MarkdownIt({
  html: false,
  breaks: true,
  typographer: true,
})

const renderedHtml = computed(() => {
  if (!props.content) return ''
  return md.render(props.content)
})
</script>

<template>
  <div class="md-render" v-html="renderedHtml" />
</template>

<style scoped>
.md-render {
  font-size: var(--fs-13);
  line-height: 1.75;
  color: var(--c-text);
  word-break: break-word;
}

/* ── 标题 ─────────────────────────────────── */
.md-render :deep(h2) {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  margin: var(--s-5) 0 var(--s-2) 0;
  padding-bottom: var(--s-1);
  border-bottom: 1px solid var(--c-border);
}

.md-render :deep(h2:first-child) {
  margin-top: 0;
}

.md-render :deep(h3) {
  font-size: var(--fs-14);
  font-weight: 600;
  color: var(--c-text);
  margin: var(--s-4) 0 var(--s-1) 0;
}

/* ── 段落 ─────────────────────────────────── */
.md-render :deep(p) {
  margin: var(--s-2) 0;
  color: var(--c-text);
}

/* ── 加粗 ─────────────────────────────────── */
.md-render :deep(strong) {
  font-weight: 600;
  color: var(--c-text);
}

/* ── 列表 ─────────────────────────────────── */
.md-render :deep(ul),
.md-render :deep(ol) {
  padding-left: var(--s-5);
  margin: var(--s-2) 0;
}

.md-render :deep(li) {
  margin: var(--s-1) 0;
}

.md-render :deep(li > ul),
.md-render :deep(li > ol) {
  margin: var(--s-1) 0 0 0;
}

/* ── 表格（分镜表） ──────────────────────── */
.md-render :deep(table) {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--fs-12);
  margin: var(--s-4) 0;
  display: block;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
}

.md-render :deep(thead) {
  position: sticky;
  top: 0;
}

.md-render :deep(th) {
  background: var(--c-surface-2);
  font-weight: 600;
  font-size: var(--fs-11);
  color: var(--c-text-2);
  text-align: left;
  padding: var(--s-2) var(--s-3);
  border-bottom: 1px solid var(--c-border-2);
  white-space: nowrap;
}

.md-render :deep(td) {
  padding: var(--s-2) var(--s-3);
  border-bottom: 1px solid var(--c-border);
  color: var(--c-text);
  vertical-align: top;
  min-width: 80px;
}

.md-render :deep(tr:nth-child(even)) {
  background: var(--c-surface-2);
}

.md-render :deep(tr:hover) {
  background: rgba(0, 0, 0, 0.02);
}

/* ── 分隔线 ───────────────────────────────── */
.md-render :deep(hr) {
  border: none;
  border-top: 1px solid var(--c-border);
  margin: var(--s-4) 0;
}

/* ── 行内代码 ─────────────────────────────── */
.md-render :deep(code) {
  font-size: var(--fs-12);
  background: var(--c-surface-2);
  padding: 1px var(--s-1);
  border-radius: 3px;
}
</style>
