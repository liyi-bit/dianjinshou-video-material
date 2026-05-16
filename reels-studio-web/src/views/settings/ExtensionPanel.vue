<script setup lang="ts">
/**
 * 浏览器插件下载页 · /settings/extension
 *
 * 纯静态页，无 API 调用。
 * 插件 ZIP 由 deploy-fe.ps1 在构建前写入 public/downloads/，
 * Nginx 直接静态服务 /downloads/reels-studio-extension.zip。
 */
import { Download, Puzzle, CheckCircle, ExternalLink } from 'lucide-vue-next'

const ZIP_URL = '/downloads/reels-studio-extension.zip'

const steps = [
  { text: '点击上方按钮下载 ZIP 文件' },
  { text: '解压 ZIP，得到一个文件夹（含 manifest.json）' },
  { text: '在 Chrome 地址栏输入 chrome://extensions/ 并回车' },
  { text: '开启右上角「开发者模式」开关' },
  { text: '点击「加载已解压的扩展程序」，选择解压后的文件夹' },
  { text: '插件图标出现在工具栏，安装完成' },
]
</script>

<template>
  <div class="ep">
    <div class="ep-head">
      <div class="ep-head-icon">
        <Puzzle :size="22" :stroke-width="1.5" />
      </div>
      <div>
        <div class="ep-title">浏览器插件</div>
        <div class="ep-sub">Reels Studio · Chrome 扩展 · Manifest V3</div>
      </div>
    </div>

    <div class="ep-card">
      <div class="ep-card-desc">
        安装插件后，在抖音等平台浏览时可一键将视频素材采集到素材库，无需手动复制链接。
      </div>
      <a :href="ZIP_URL" download class="ep-download-btn">
        <Download :size="16" :stroke-width="1.5" />
        下载插件 ZIP
      </a>
    </div>

    <div class="ep-section-title">安装步骤</div>

    <ol class="ep-steps">
      <li v-for="(step, i) in steps" :key="i" class="ep-step">
        <span class="ep-step-num">{{ i + 1 }}</span>
        <span class="ep-step-text">
          <template v-if="i === 2">
            在 Chrome 地址栏输入
            <a href="chrome://extensions/" class="ep-chrome-link" @click.prevent>
              chrome://extensions/
              <ExternalLink :size="11" :stroke-width="1.5" style="vertical-align: middle;" />
            </a>
            并回车
          </template>
          <template v-else>{{ step.text }}</template>
        </span>
      </li>
    </ol>

    <div class="ep-note">
      <CheckCircle :size="14" :stroke-width="1.5" class="ep-note-icon" />
      <span>仅支持 Chrome / Edge 等 Chromium 内核浏览器；Safari / Firefox 暂不支持。</span>
    </div>
  </div>
</template>

<style scoped>
.ep {
  display: flex;
  flex-direction: column;
  gap: var(--s-5);
  padding: var(--s-1);
}

.ep-head {
  display: flex;
  align-items: center;
  gap: var(--s-3);
}

.ep-head-icon {
  width: 44px;
  height: 44px;
  border-radius: var(--r-lg);
  background: var(--c-primary-bg);
  color: var(--c-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.ep-title {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.ep-sub {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-top: 2px;
  font-family: var(--font-mono);
}

.ep-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: var(--s-5);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-4);
  box-shadow: var(--sh-2);
}

.ep-card-desc {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  line-height: 1.6;
  max-width: 480px;
}

.ep-download-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-4);
  background: var(--c-primary);
  color: #fff;
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
  transition: opacity var(--dur-fast);
  flex-shrink: 0;
}

.ep-download-btn:hover {
  opacity: 0.88;
}

.ep-section-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.ep-steps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.ep-step {
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
}

.ep-step-num {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text-2);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 1px;
}

.ep-step-text {
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.6;
  padding-top: 3px;
}

.ep-chrome-link {
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  color: var(--c-primary);
  background: var(--c-primary-bg);
  padding: 1px 6px;
  border-radius: var(--r-sm);
  cursor: default;
  text-decoration: none;
}

.ep-note {
  display: flex;
  align-items: flex-start;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.6;
}

.ep-note-icon {
  flex-shrink: 0;
  margin-top: 1px;
  color: var(--c-success);
}
</style>
