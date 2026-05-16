<script setup lang="ts">
/**
 * P05 · 整体分析面板(占坑静态)
 * 第一版只渲染表单结构,不接 API。M3 接 AI 整体分析 + 标签库切换。
 */
import { Construction } from 'lucide-vue-next'
</script>

<template>
  <div class="op-root">
    <header class="op-head">
      <div class="op-title">
        <span class="op-title-text">整体分析</span>
        <span class="op-lib">默认标签库 · 泛知识</span>
      </div>
    </header>

    <div class="op-scroll">
      <section class="op-section">
        <div class="op-section-h">脚本整体评述</div>
        <textarea
          class="op-textarea"
          rows="5"
          placeholder="从脚本结构进行整体分析,例如开头文案运用了什么技巧、中间表达了什么诱人的卖点、结尾如何处理…"
          disabled
        />
      </section>

      <section class="op-section">
        <div class="op-section-h">素材标签</div>
        <div class="op-dim">
          <div class="op-dim-label">脚本结构 · 视频形式</div>
          <div class="op-dim-body">
            <span class="op-chip">真人出镜</span>
            <span class="op-chip-add">+</span>
          </div>
        </div>
        <div class="op-dim">
          <div class="op-dim-label">脚本结构 · 前 3 秒停留</div>
          <div class="op-dim-body">
            <span class="op-chip">猎奇揭秘</span>
            <span class="op-chip-add">+</span>
          </div>
        </div>
        <div class="op-dim">
          <div class="op-dim-label">脚本结构 · 卖点点击</div>
          <div class="op-dim-body">
            <span class="op-chip-add">+ 搜索或输入标签</span>
          </div>
        </div>
        <div class="op-dim">
          <div class="op-dim-label">脚本结构 · 引导转化</div>
          <div class="op-dim-body">
            <span class="op-chip-add">+ 搜索或输入标签</span>
          </div>
        </div>
      </section>

      <section class="op-section">
        <div class="op-section-h">人群洞察</div>
        <div class="op-dim">
          <div class="op-dim-label">目标人群画像</div>
          <div class="op-dim-body">
            <span class="op-chip">亲子家庭</span>
            <span class="op-chip">30-45 岁</span>
            <span class="op-chip-add">+</span>
          </div>
        </div>
      </section>

      <div class="op-soon">
        <Construction :size="14" :stroke-width="1.5" />
        整体分析功能尚未实装,第一版仅样式占位
      </div>
    </div>
  </div>
</template>

<style scoped>
.op-root {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}
.op-head {
  padding: var(--s-3);
  border-bottom: 1px solid var(--c-border);
}
.op-title {
  display: flex;
  align-items: baseline;
  gap: var(--s-2);
}
.op-title-text {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}
.op-lib {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}
.op-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--s-3);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}
.op-section-h {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text);
  margin-bottom: var(--s-2);
}
.op-textarea {
  width: 100%;
  resize: vertical;
  padding: var(--s-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface-2);
  color: var(--c-text-2);
  font-size: var(--fs-12);
  line-height: 1.6;
}
.op-textarea:focus { outline: none; border-color: var(--c-primary); box-shadow: var(--sh-focus); }

.op-dim {
  margin-bottom: var(--s-3);
}
.op-dim-label {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-bottom: var(--s-1);
}
.op-dim-body {
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-1);
}
.op-chip {
  display: inline-flex;
  align-items: center;
  padding: 2px var(--s-2);
  border-radius: 999px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: var(--fs-11);
}
.op-chip-add {
  display: inline-flex;
  align-items: center;
  padding: 2px var(--s-2);
  border-radius: 999px;
  border: 1px dashed var(--c-border-2);
  color: var(--c-text-3);
  font-size: var(--fs-11);
}
.op-soon {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  background: var(--c-surface-2);
  color: var(--c-text-3);
  font-size: var(--fs-11);
}
</style>
