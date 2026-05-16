# Reels Studio · 浏览器插件 MVP

> 单条抖音视频「一键入库」插件 · Manifest V3 + Vue 3 + Vite + CRXJS

---

## 当前进度

- ✅ **E1 项目脚手架**(本仓库)
- ✅ **E2 Popup 登录态**(`chrome.storage.local` 读 sa-token / display-name,未登录跳主站登录)
- 🟡 **E3 单条采集**(content script 抓 url stub,真实 og:* + DOM 选择器抓取留实装)
- ⏸ **E4 调 URL 导入 API**(等 E5 后端 CORS 白名单)
- ⏸ **E5 后端 CORS**(等 backend 窗口空窗时做)
- ⏸ E6 采集反馈 toast
- ⏸ E7 本地装包 + 5/5 真实视频冒烟

详见 `collab/plans/EXT-MVP.md`。

---

## 本地开发

```bash
cd reels-studio-extension
npm install
npm run dev          # 起 vite + crx,生成 dist/(开发模式 hot reload)
# 或
npm run build        # 一次性产出 dist/
```

### 装包到 Chrome

1. 打开 `chrome://extensions`
2. 右上角打开「开发者模式」
3. 点「加载已解压的扩展程序」
4. 选 `reels-studio-extension/dist/`
5. 工具栏上点 Reels Studio 图标 → 打开 Popup

---

## 项目结构

```
reels-studio-extension/
├── manifest.json              # MV3 manifest
├── vite.config.ts             # vite + @crxjs/vite-plugin
├── package.json
├── tsconfig.{json,app,node}.json
├── src/
│   ├── popup/
│   │   ├── index.html         # popup 入口 html
│   │   ├── main.ts            # createApp(Popup)
│   │   ├── Popup.vue          # popup 主组件
│   │   ├── tokens.css         # 设计 token(同 reels-studio-web 苹果风)
│   │   └── shims-vue.d.ts
│   ├── background/
│   │   └── service-worker.ts  # MV3 background SW
│   └── content/
│       └── douyin.ts          # 抖音页面 content script
└── README.md
```

---

## 关键约束(同 reels-studio-web)

- **设计 token 单一真值**:所有颜色 / 间距 / 圆角 / 阴影 / 字号必须用 `tokens.css` 的 `var(--*)`,**禁裸 hex / Tailwind gray / shadow-sm**(F7 硬约束,见 `collab/design-system/DESIGN.md`)
- **不动 reels-studio-server / reels-studio-web 任何代码**:本插件只调已 stable 的 `POST /api/v1/capture/url-import`(M1-008 契约)
- **MVP 不追求完整度**:小红书 / 快手 / B 站 / Side Panel / 批量 / Chrome Web Store 上架 全部推迟 M2-Sprint3。MVP 只证明闭环可行

---

## 开发者注意

### chrome 类型

`@types/chrome` 已装,Popup / Service Worker / Content Script 均可直接用 `chrome.storage` / `chrome.tabs` / `chrome.runtime` 等 API,完整类型支持。

### 设计 token 同步

`src/popup/tokens.css` 是从 `reels-studio-web/src/assets/tokens.css` **手抄子集**(只取 popup 用得到的)。reels-studio-web 升级 token 时**手动同步**(未来可写脚本)。

### 跨源 fetch

E4 实装时 fetch 主站 API 必须等 backend 完成 E5 CORS 白名单(允许 `chrome-extension://*` 源),否则 preflight 会被拒。
