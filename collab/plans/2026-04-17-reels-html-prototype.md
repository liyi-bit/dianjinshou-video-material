# Reels Studio 可点击 HTML 原型实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 产出一份可点击、可切换状态、可打开弹窗的纯静态 HTML 原型，用于拿到网页端 AI 进行金色风格重新设计，回来后 diff `tokens.css` 即可落地样式。

**Architecture:** 单入口 `index.html` 承载 SPA 壳；所有 18 个视图与 15+ 个弹窗以 `<template>` 标签内嵌，JS 通过克隆注入到渲染区；hash routing 控制视图切换；所有交互（弹窗/抽屉/tab/筛选/角色切换）靠 vanilla JS；TipTap/video.js/Konva 复杂组件用 PNG 占位图 + 标注说明；样式完全复用项目 `tokens.css`，新增 `components.css`/`views.css` 承载原型布局。

**Tech Stack:** 纯 HTML5 + CSS3（CSS Variables） + 原生 JavaScript（ES2020，无框架，无打包） + Chart.js（CDN，仅用于数据看板图表） + 项目现有 `collab/design-system/tokens.css`

**交付位置:** `docs/prototype/` (新建目录)

**预计工时:** 14–18 小时（档 B = C- 档：真交互的通用部分 + 复杂组件占位）

**测试策略说明:** 本项目是一次性静态原型，不落地业务逻辑。跳过单元测试，改用每个 Task 结尾的"人工点测 checklist"作为验收手段。

---

## 文件结构

```
docs/prototype/
├── index.html                    # 入口 + 所有 template 片段
├── README.md                     # 给 AI 的换肤指南 + 给人的使用说明
├── styles/
│   ├── tokens.css                # 从 collab/design-system/tokens.css 复制,AI 主要改这里
│   ├── base.css                  # CSS reset + typography + 全局滚动条
│   ├── layout.css                # AppShell(SideNav + Header + 内容区)
│   ├── components.css            # 按钮/卡片/表单/徽章/Toast/Dialog/Drawer/Popover
│   └── views.css                 # 各视图专属样式(分区注释清晰)
├── scripts/
│   ├── mock-data.js              # 假数据(用户/工作区/素材/脚本/审片/成品/团队)
│   ├── router.js                 # hash routing + 视图生命周期
│   ├── ui.js                     # 弹窗/抽屉/tab/下拉通用控制
│   ├── state-switcher.js         # 右下角浮层:角色/数据量/当前路由
│   ├── views/
│   │   ├── dashboard.js          # 复杂视图的初始化脚本(数据填充 + 图表)
│   │   ├── library.js            # 素材库:筛选/选择/详情抽屉
│   │   ├── script.js
│   │   ├── review.js
│   │   ├── breakdown.js
│   │   ├── team.js
│   │   └── settings.js
│   └── app.js                    # 启动:路由注册 + 全局事件绑定
└── placeholders/
    ├── tiptap-editor.png         # 分镜脚本编辑器全景截图
    ├── video-timeline.png        # 拉片视频 + 时间轴截图
    ├── konva-canvas.png          # 爆点框选画布截图
    ├── echarts-trend.png         # 趋势图(可选,仪表盘可改用 Chart.js 真图)
    └── asset-thumbnails/         # 素材缩略图 6-8 张
```

**单一 index.html 的理由:** 双击即开,无需起本地服务;AI 在网页端改样式时一个文件看到所有结构;`<template>` 只在被路由激活时 clone 到 DOM,性能可控。

**文件职责边界:**
- `tokens.css` = 仅设计 token(颜色/圆角/阴影/间距),AI 主要改这个
- `components.css` = 跨视图复用的组件样式(AI 可微调但不应新增变量)
- `views.css` = 视图独有布局(AI 改这里调排版)
- HTML 结构 = 原则上不让 AI 改,只换文案/微调 class

---

## Task 1: 项目骨架 + tokens 迁移 + 空 SPA 壳

**目标:** 建起目录、复制 tokens、写出能跑通"路由切换"的最小骨架。

**Files:**
- Create: `docs/prototype/index.html`
- Create: `docs/prototype/styles/tokens.css` (从 `collab/design-system/tokens.css` 复制)
- Create: `docs/prototype/styles/base.css`
- Create: `docs/prototype/styles/layout.css` (先留占位)
- Create: `docs/prototype/styles/components.css` (先留占位)
- Create: `docs/prototype/styles/views.css` (先留占位)
- Create: `docs/prototype/scripts/router.js`
- Create: `docs/prototype/scripts/app.js`
- Create: `docs/prototype/scripts/mock-data.js`
- Create: `docs/prototype/scripts/ui.js`
- Create: `docs/prototype/placeholders/` (空目录)

**Steps:**

- [ ] **Step 1.1: 建目录 + 复制 tokens.css**

```bash
mkdir -p docs/prototype/styles docs/prototype/scripts/views docs/prototype/placeholders
cp collab/design-system/tokens.css docs/prototype/styles/tokens.css
```

验证: `ls docs/prototype/styles/tokens.css` 能列出文件。

- [ ] **Step 1.2: 写 base.css**

```css
/* docs/prototype/styles/base.css */
*, *::before, *::after { box-sizing: border-box; }
html, body { margin: 0; padding: 0; }
body {
  font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 14px;
  line-height: 1.5;
  color: var(--c-text);
  background: var(--c-bg);
  -webkit-font-smoothing: antialiased;
}
a { color: inherit; text-decoration: none; }
button { font: inherit; cursor: pointer; border: none; background: none; padding: 0; }
input, textarea, select { font: inherit; }
img { display: block; max-width: 100%; }
::-webkit-scrollbar { width: 8px; height: 8px; }
::-webkit-scrollbar-thumb { background: var(--c-border-2); border-radius: 4px; }
::-webkit-scrollbar-track { background: transparent; }
```

- [ ] **Step 1.3: 写 index.html 骨架**

```html
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=1440">
  <title>Reels Studio · 原型</title>
  <link rel="stylesheet" href="styles/tokens.css">
  <link rel="stylesheet" href="styles/base.css">
  <link rel="stylesheet" href="styles/layout.css">
  <link rel="stylesheet" href="styles/components.css">
  <link rel="stylesheet" href="styles/views.css">
</head>
<body>
  <div id="app"></div>

  <!-- 所有视图 template 之后添加在此处 -->
  <template id="view-placeholder">
    <section class="view-placeholder">
      <h1>Hello Reels Studio Prototype</h1>
      <p>当前 hash: <code id="hash-debug"></code></p>
    </section>
  </template>

  <script src="scripts/mock-data.js"></script>
  <script src="scripts/ui.js"></script>
  <script src="scripts/router.js"></script>
  <script src="scripts/app.js"></script>
</body>
</html>
```

- [ ] **Step 1.4: 写 router.js(最小可用)**

```javascript
// docs/prototype/scripts/router.js
const Router = (() => {
  const routes = new Map()
  const app = () => document.getElementById('app')

  function register(hash, config) {
    routes.set(hash, config) // { templateId, onMount?, onUnmount? }
  }

  let currentUnmount = null
  function render() {
    const hash = location.hash.slice(1) || '/dashboard'
    const match = findRoute(hash)
    if (!match) return renderNotFound()

    if (currentUnmount) currentUnmount()
    const tpl = document.getElementById(match.config.templateId)
    if (!tpl) return renderMissing(match.config.templateId)

    app().innerHTML = ''
    app().appendChild(tpl.content.cloneNode(true))
    currentUnmount = match.config.onMount?.(match.params) || null

    const debug = document.getElementById('hash-debug')
    if (debug) debug.textContent = hash
  }

  function findRoute(hash) {
    // 精确匹配优先
    if (routes.has(hash)) return { config: routes.get(hash), params: {} }
    // 带参数匹配:/breakdown/:id
    for (const [pattern, config] of routes) {
      const re = new RegExp('^' + pattern.replace(/:([^/]+)/g, '(?<$1>[^/]+)') + '$')
      const m = hash.match(re)
      if (m) return { config, params: m.groups || {} }
    }
    return null
  }

  function renderNotFound() {
    app().innerHTML = '<section style="padding:40px">路由未找到: ' + location.hash + '</section>'
  }
  function renderMissing(id) {
    app().innerHTML = '<section style="padding:40px">模板缺失: #' + id + '</section>'
  }

  window.addEventListener('hashchange', render)
  window.addEventListener('DOMContentLoaded', render)

  return { register }
})()
```

- [ ] **Step 1.5: 写 ui.js/mock-data.js/app.js 空壳**

```javascript
// docs/prototype/scripts/mock-data.js
const Mock = {
  currentUser: { id: 1, name: '张三', avatar: '' },
  currentWorkspace: { id: 'ws-1', name: '默认工作区', role: 'org_admin' },
  roles: ['org_admin', 'editor', 'reviewer'],
  workspaces: [
    { id: 'ws-1', name: '默认工作区', role: 'org_admin' },
    { id: 'ws-2', name: '短视频团队', role: 'editor' },
  ],
  // 其他数据后续任务填充
}
```

```javascript
// docs/prototype/scripts/ui.js
const UI = {
  openDialog(id) {/* Task 6 填充 */},
  closeDialog(id) {/* Task 6 填充 */},
  openDrawer(id) {/* Task 6 填充 */},
  closeDrawer(id) {/* Task 6 填充 */},
}
```

```javascript
// docs/prototype/scripts/app.js
Router.register('/dashboard', { templateId: 'view-placeholder' })
Router.register('/library',   { templateId: 'view-placeholder' })
```

- [ ] **Step 1.6: 人工验收**

在浏览器双击 `docs/prototype/index.html`。预期:
- 看到 "Hello Reels Studio Prototype"
- 地址栏改 `#/library` 或 `#/dashboard`,下方 `hash` 值更新
- F12 无 CSS/JS 报错
- `document.documentElement` computed style 能看到 `--c-primary: #D4AF37`

- [ ] **Step 1.7: 提交**

```bash
git add docs/prototype/
git commit -m "全栈: 初始化 HTML 原型骨架 + tokens 迁移"
```

---

## Task 2: AppShell 布局(侧边栏 + 顶栏 + 内容区)

**目标:** 实现真实项目的 AppLayout 外壳,侧边栏可点击切路由,顶栏含工作区切换+通知+用户菜单+角色切换。

**参考源文件:** `reels-studio-web/src/layouts/AppLayout.vue`, `reels-studio-web/src/components/SideNav.vue`, `reels-studio-web/src/components/GlobalHeader.vue`

**Files:**
- Modify: `docs/prototype/index.html` (添加 `<template id="shell-app">` 和所有视图 template 包裹壳)
- Modify: `docs/prototype/styles/layout.css` (完整布局)
- Modify: `docs/prototype/scripts/router.js` (渲染时先注入 shell,再注入视图)
- Modify: `docs/prototype/scripts/app.js` (为每个路由挂载高亮逻辑)

**Steps:**

- [ ] **Step 2.1: 在 index.html 追加 shell template**

```html
<!-- 对应 reels-studio-web/src/layouts/AppLayout.vue -->
<template id="shell-app">
  <div class="app-shell">
    <aside class="side-nav">
      <div class="side-nav__logo">
        <span class="logo-dot"></span>
        <span class="logo-text">Reels Studio</span>
      </div>
      <nav class="side-nav__menu">
        <a href="#/dashboard" data-nav="dashboard" class="nav-item"><span class="nav-icon">▦</span>仪表盘</a>
        <a href="#/library"   data-nav="library"   class="nav-item"><span class="nav-icon">▣</span>素材库</a>
        <a href="#/script"    data-nav="script"    class="nav-item"><span class="nav-icon">▤</span>脚本</a>
        <a href="#/review"    data-nav="review"    class="nav-item"><span class="nav-icon">✓</span>审片</a>
        <a href="#/finals"    data-nav="finals"    class="nav-item"><span class="nav-icon">★</span>成品</a>
        <a href="#/publish"   data-nav="publish"   class="nav-item"><span class="nav-icon">↗</span>分发</a>
        <a href="#/analytics" data-nav="analytics" class="nav-item"><span class="nav-icon">⌘</span>数据</a>
      </nav>
      <div class="side-nav__footer" data-role-gate="org_admin">
        <a href="#/team"     data-nav="team"     class="nav-item"><span class="nav-icon">◎</span>团队</a>
        <a href="#/settings/workspace" data-nav="settings" class="nav-item"><span class="nav-icon">⚙</span>设置</a>
      </div>
    </aside>
    <div class="app-shell__main">
      <header class="app-header">
        <div class="app-header__left">
          <button class="ws-switcher" id="ws-switcher-btn">
            <span class="ws-switcher__name">默认工作区</span>
            <span class="ws-switcher__caret">▾</span>
          </button>
        </div>
        <div class="app-header__right">
          <button class="icon-btn" id="notif-btn" aria-label="通知"><span>🔔</span><span class="badge-dot"></span></button>
          <button class="user-menu" id="user-menu-btn">
            <span class="avatar"></span>
            <span class="user-menu__name">张三</span>
          </button>
        </div>
      </header>
      <main class="app-main" id="view-outlet"></main>
    </div>
  </div>
</template>
```

- [ ] **Step 2.2: 写 layout.css**

```css
/* docs/prototype/styles/layout.css */
.app-shell { display: grid; grid-template-columns: 232px 1fr; min-height: 100vh; }

.side-nav {
  background: var(--c-surface);
  border-right: 1px solid var(--c-border);
  padding: var(--s-4) var(--s-3);
  display: flex; flex-direction: column; gap: var(--s-2);
}
.side-nav__logo { display: flex; align-items: center; gap: var(--s-2); padding: var(--s-2) var(--s-3); font-weight: 600; font-size: 15px; }
.logo-dot { width: 10px; height: 10px; border-radius: 50%; background: var(--c-primary); }
.side-nav__menu { display: flex; flex-direction: column; gap: var(--s-1); }
.side-nav__footer { margin-top: auto; display: flex; flex-direction: column; gap: var(--s-1); border-top: 1px solid var(--c-border-soft); padding-top: var(--s-2); }

.nav-item {
  display: flex; align-items: center; gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-md);
  color: var(--c-text-2);
  font-size: 14px;
  transition: background .15s, color .15s;
}
.nav-item:hover { background: var(--c-surface-2); color: var(--c-text); }
.nav-item.is-active { background: var(--c-primary-bg); color: var(--c-primary); font-weight: 500; }
.nav-icon { font-size: 16px; width: 20px; text-align: center; }

.app-shell__main { display: grid; grid-template-rows: 56px 1fr; min-width: 0; }
.app-header {
  display: flex; justify-content: space-between; align-items: center;
  padding: 0 var(--s-6);
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
}
.app-header__right { display: flex; align-items: center; gap: var(--s-3); }
.ws-switcher { display: flex; align-items: center; gap: var(--s-1); padding: var(--s-2) var(--s-3); border-radius: var(--r-md); color: var(--c-text); font-weight: 500; }
.ws-switcher:hover { background: var(--c-surface-2); }
.icon-btn { position: relative; width: 32px; height: 32px; border-radius: var(--r-md); display: grid; place-items: center; }
.icon-btn:hover { background: var(--c-surface-2); }
.badge-dot { position: absolute; top: 6px; right: 6px; width: 6px; height: 6px; border-radius: 50%; background: var(--c-danger); }
.user-menu { display: flex; align-items: center; gap: var(--s-2); padding: var(--s-1) var(--s-2); border-radius: var(--r-md); }
.user-menu:hover { background: var(--c-surface-2); }
.avatar { width: 28px; height: 28px; border-radius: 50%; background: linear-gradient(135deg, var(--c-primary), var(--c-purple)); }

.app-main { overflow: auto; padding: var(--s-6); }
```

- [ ] **Step 2.3: router.js 改造成"shell + view 双注入"**

在 `render()` 中: 先 clone `shell-app` 模板,再找到 `view-outlet` 节点,把目标 view template clone 注入进去;然后根据 `currentRoute.nav` 设置对应 nav-item 的 `is-active`。

完整替换 `router.js` 里 `render()`:

```javascript
function render() {
  const hash = location.hash.slice(1) || '/dashboard'
  const match = findRoute(hash)
  if (!match) return renderNotFound()

  if (currentUnmount) currentUnmount()

  const useShell = match.config.shell !== false
  app().innerHTML = ''
  let outlet = app()

  if (useShell) {
    const shell = document.getElementById('shell-app').content.cloneNode(true)
    app().appendChild(shell)
    outlet = document.getElementById('view-outlet')
    // 绑定侧边栏高亮
    document.querySelectorAll('.nav-item').forEach(a => {
      a.classList.toggle('is-active', a.dataset.nav === match.config.nav)
    })
  }

  const tpl = document.getElementById(match.config.templateId)
  if (!tpl) return renderMissing(match.config.templateId)
  outlet.appendChild(tpl.content.cloneNode(true))
  currentUnmount = match.config.onMount?.(match.params) || null
}
```

- [ ] **Step 2.4: app.js 注册"无壳"的登录/选工作区路由**

```javascript
Router.register('/login',            { templateId: 'view-login', shell: false })
Router.register('/workspace-select', { templateId: 'view-workspace-select', shell: false })
Router.register('/dashboard',        { templateId: 'view-dashboard', nav: 'dashboard' })
// 其余路由后续 Task 注册
```

- [ ] **Step 2.5: 人工验收**

打开 `index.html`。预期:
- 直接看到侧边栏 + 顶栏 + 空内容区
- 点侧边栏每一项,URL hash 变化,active 高亮切换
- `#/login` 不显示 shell,只有空 app 容器

- [ ] **Step 2.6: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型 AppShell 侧边栏 + 顶栏布局"
```

---

## Task 3: 登录 + 选工作区视图

**参考源:** `reels-studio-web/src/views/login/LoginPage.vue`, `WorkspaceSelect.vue`

**Files:**
- Modify: `docs/prototype/index.html` (添加 `view-login`, `view-workspace-select` template)
- Modify: `docs/prototype/styles/views.css` (登录页样式)

**Steps:**

- [ ] **Step 3.1: 在 index.html 添加两个 template**

```html
<!-- 对应 reels-studio-web/src/views/login/LoginPage.vue -->
<template id="view-login">
  <section class="login-page">
    <div class="login-card">
      <div class="login-card__logo"><span class="logo-dot"></span>Reels Studio</div>
      <h1 class="login-card__title">登录你的工作空间</h1>
      <p class="login-card__subtitle">短视频团队的全流程协作平台</p>
      <form class="login-form" onsubmit="event.preventDefault(); location.hash = '#/workspace-select'">
        <label class="field">
          <span class="field__label">账号</span>
          <input class="input" type="text" placeholder="邮箱 / 手机号" value="demo@reels.studio">
        </label>
        <label class="field">
          <span class="field__label">密码</span>
          <input class="input" type="password" placeholder="••••••••" value="demo">
        </label>
        <div class="login-form__row">
          <label class="checkbox"><input type="checkbox" checked> 7 天内免登录</label>
          <a class="link-muted" href="#">忘记密码</a>
        </div>
        <button class="btn btn--primary btn--block" type="submit">登录</button>
      </form>
      <div class="login-card__foot">没有账号? <a class="link" href="#">联系管理员</a></div>
    </div>
  </section>
</template>

<!-- 对应 reels-studio-web/src/views/login/WorkspaceSelect.vue -->
<template id="view-workspace-select">
  <section class="ws-select-page">
    <div class="ws-select__hero">
      <h1>选择一个工作空间</h1>
      <p>你可以同时属于多个团队的工作空间</p>
    </div>
    <div class="ws-grid" id="ws-select-grid">
      <!-- JS 填充 -->
    </div>
    <button class="btn btn--ghost" onclick="UI.openDialog('dialog-create-workspace')">+ 创建新工作空间</button>
  </section>
</template>
```

- [ ] **Step 3.2: views.css 添加登录/选工作区样式 + 通用 btn/input/field**

```css
/* === 表单原语(对应 collab/design-system/form-primitives.md) === */
.field { display: flex; flex-direction: column; gap: var(--s-1); }
.field__label { font-size: 13px; color: var(--c-text-2); }
.input {
  height: 40px; padding: 0 var(--s-3);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface);
  transition: border-color .15s, box-shadow .15s;
}
.input:focus { outline: none; border-color: var(--c-primary); box-shadow: 0 0 0 3px var(--c-primary-bg); }
.checkbox { display: inline-flex; align-items: center; gap: var(--s-1); color: var(--c-text-2); font-size: 13px; }
.link { color: var(--c-primary); }
.link-muted { color: var(--c-text-2); font-size: 13px; }
.link-muted:hover { color: var(--c-primary); }

.btn { display: inline-flex; align-items: center; justify-content: center; gap: var(--s-1); height: 36px; padding: 0 var(--s-4); border-radius: var(--r-md); font-weight: 500; transition: background .15s, opacity .15s; }
.btn--primary { background: var(--c-primary); color: #fff; }
.btn--primary:hover { background: var(--c-primary-hover); }
.btn--ghost { background: transparent; color: var(--c-text); border: 1px solid var(--c-border); }
.btn--ghost:hover { background: var(--c-surface-2); }
.btn--danger { background: var(--c-danger); color: #fff; }
.btn--block { width: 100%; }
.btn--sm { height: 28px; padding: 0 var(--s-3); font-size: 13px; }

/* === 登录页 === */
.login-page { min-height: 100vh; display: grid; place-items: center; background: linear-gradient(180deg, var(--c-bg) 0%, var(--c-primary-bg) 100%); }
.login-card { width: 400px; padding: var(--s-8); background: var(--c-surface); border-radius: var(--r-xl); box-shadow: 0 12px 40px rgba(0,0,0,.08); }
.login-card__logo { display: flex; align-items: center; gap: var(--s-2); font-weight: 600; }
.login-card__title { margin: var(--s-6) 0 var(--s-1); font-size: 22px; }
.login-card__subtitle { color: var(--c-text-2); margin: 0 0 var(--s-6); }
.login-form { display: flex; flex-direction: column; gap: var(--s-4); }
.login-form__row { display: flex; justify-content: space-between; align-items: center; }
.login-card__foot { text-align: center; margin-top: var(--s-6); color: var(--c-text-2); font-size: 13px; }

/* === 选工作区 === */
.ws-select-page { max-width: 960px; margin: 80px auto; padding: 0 var(--s-6); }
.ws-select__hero { text-align: center; margin-bottom: var(--s-8); }
.ws-select__hero h1 { margin: 0 0 var(--s-2); font-size: 28px; }
.ws-select__hero p { color: var(--c-text-2); margin: 0; }
.ws-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: var(--s-4); margin-bottom: var(--s-6); }
.ws-card { padding: var(--s-5); background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); cursor: pointer; transition: border-color .15s, transform .15s; }
.ws-card:hover { border-color: var(--c-primary); transform: translateY(-2px); }
.ws-card__name { font-weight: 600; margin-bottom: var(--s-1); }
.ws-card__role { font-size: 12px; color: var(--c-text-2); padding: 2px 8px; background: var(--c-surface-2); border-radius: var(--r-sm); display: inline-block; }
```

- [ ] **Step 3.3: app.js 挂载选工作区填充逻辑**

```javascript
Router.register('/workspace-select', {
  templateId: 'view-workspace-select', shell: false,
  onMount() {
    const grid = document.getElementById('ws-select-grid')
    grid.innerHTML = Mock.workspaces.map(ws => `
      <div class="ws-card" onclick="location.hash = '#/dashboard'">
        <div class="ws-card__name">${ws.name}</div>
        <div class="ws-card__role">${roleLabel(ws.role)}</div>
      </div>
    `).join('')
  }
})

function roleLabel(r) {
  return { org_admin: '管理员', editor: '剪辑师', reviewer: '审片人' }[r] || r
}
```

- [ ] **Step 3.4: 人工验收**

- `#/login` 显示登录卡片,点"登录"跳到 `#/workspace-select`
- 选工作区页显示 2 张卡片,点任一张跳到 `#/dashboard`
- 视觉风格和苹果 HIG 接近(浅灰底 + 白卡片 + 蓝色 CTA)

- [ ] **Step 3.5: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型登录页 + 选工作区视图"
```

---

## Task 4: mock 数据全量填充

**目标:** 一次性把所有后续视图需要的假数据写好,避免后面每个任务重复造。

**Files:**
- Modify: `docs/prototype/scripts/mock-data.js`

**Steps:**

- [ ] **Step 4.1: 填充完整 mock**

```javascript
// docs/prototype/scripts/mock-data.js
const Mock = {
  currentUser: { id: 1, name: '张三', avatar: '', email: 'demo@reels.studio' },
  currentWorkspace: { id: 'ws-1', name: '默认工作区', role: 'org_admin' },
  roles: ['org_admin', 'editor', 'reviewer'],
  workspaces: [
    { id: 'ws-1', name: '默认工作区', role: 'org_admin' },
    { id: 'ws-2', name: '短视频团队', role: 'editor' },
  ],

  // 素材库
  libraries: [
    { id: 'lib-1', name: '主素材库', assetCount: 128, folderCount: 12 },
    { id: 'lib-2', name: '竞品参考', assetCount: 46, folderCount: 3 },
  ],
  folders: [
    { id: 'f-1', libId: 'lib-1', name: '口播合集', parentId: null, count: 24 },
    { id: 'f-2', libId: 'lib-1', name: '产品展示', parentId: null, count: 18 },
    { id: 'f-3', libId: 'lib-1', name: '特写镜头', parentId: 'f-2', count: 7 },
  ],
  assets: genAssets(24),       // 辅助函数生成 24 条
  assetTypes: ['video', 'image', 'audio'],
  analysisStatuses: ['pending', 'parsing', 'success', 'failed'],

  // 脚本
  scripts: [
    { id: 's-1', title: '618 预热主文案 v3', status: 'draft',     scenes: 8, updatedAt: '2 小时前', author: '张三' },
    { id: 's-2', title: '秋季新品口播脚本',   status: 'reviewing', scenes: 12, updatedAt: '昨天',    author: '李四' },
    { id: 's-3', title: '品牌故事 60s',       status: 'approved',  scenes: 6, updatedAt: '3 天前',   author: '王五' },
  ],
  scriptStatuses: {
    draft: { label: '草稿', color: 'neutral' },
    reviewing: { label: '审片中', color: 'warning' },
    approved: { label: '已通过', color: 'success' },
    rejected: { label: '被驳回', color: 'danger' },
  },

  // 审片
  reviews: [
    { id: 'r-1', script: '618 预热主文案 v3', stage: '初审', status: 'pending',  reviewer: '王五', dueAt: '今天 18:00' },
    { id: 'r-2', script: '秋季新品口播脚本',   stage: '复审', status: 'changes', reviewer: '赵六', dueAt: '明天 12:00' },
    { id: 'r-3', script: '品牌故事 60s',       stage: '终审', status: 'approved', reviewer: '张三', dueAt: '已完成' },
  ],
  reviewComments: [
    { id: 'rc-1', author: '王五', timecode: '00:12', content: '这里节奏再快一点,视觉冲击不够', resolved: false },
    { id: 'rc-2', author: '赵六', timecode: '00:34', content: '口播和画面不同步',                 resolved: true  },
    { id: 'rc-3', author: '王五', timecode: '00:58', content: '结尾 CTA 不够明确',               resolved: false },
  ],

  // 成品
  finals: [
    { id: 'fi-1', title: '618 预热 · 抖音横版 v1', duration: '00:58', platforms: ['douyin'],           status: 'ready'       },
    { id: 'fi-2', title: '618 预热 · 小红书竖版',  duration: '00:45', platforms: ['xhs'],              status: 'published'   },
    { id: 'fi-3', title: '品牌故事 · 视频号 60s',  duration: '01:00', platforms: ['wxchannel', 'bili'], status: 'scheduled' },
  ],

  // 拉片爆点
  hotspots: [
    { id: 'h-1', timecode: '00:03', type: '悬念钩子',   level: 'S', content: '前三秒抛出"99% 的人都做错了"' },
    { id: 'h-2', timecode: '00:15', type: '产品卖点',   level: 'A', content: '突出"半价"字样的大字弹出'      },
    { id: 'h-3', timecode: '00:42', type: 'CTA',       level: 'A', content: '主播说"点右下角小黄车"'        },
  ],

  // 团队
  teamMembers: [
    { id: 'u-1', name: '张三', email: 'zhang@reels.studio', role: 'org_admin', joinedAt: '2024-01-15' },
    { id: 'u-2', name: '李四', email: 'li@reels.studio',    role: 'editor',    joinedAt: '2024-03-22' },
    { id: 'u-3', name: '王五', email: 'wang@reels.studio',  role: 'reviewer',  joinedAt: '2024-06-10' },
  ],

  // 通知
  notifications: [
    { id: 'n-1', title: '王五 评论了你的脚本',   time: '5 分钟前', unread: true  },
    { id: 'n-2', title: 'AI 解析完成:618 口播', time: '1 小时前', unread: true  },
    { id: 'n-3', title: '审片任务已完成',        time: '昨天',     unread: false },
  ],
}

function genAssets(n) {
  const titles = ['新品特写','口播片段','空镜','片头','转场','产品展示','环境氛围']
  const arr = []
  for (let i = 1; i <= n; i++) {
    const t = titles[i % titles.length]
    const statuses = ['pending','parsing','success','success','success','failed']
    arr.push({
      id: 'a-' + i,
      title: `${t} #${String(i).padStart(3, '0')}`,
      type: i % 5 === 0 ? 'image' : (i % 7 === 0 ? 'audio' : 'video'),
      duration: i % 5 === 0 ? '' : `00:${String(10 + (i * 3) % 50).padStart(2, '0')}`,
      analysisStatus: statuses[i % statuses.length],
      reviewStatus: i % 3 === 0 ? 'reviewed' : 'pending',
      tags: ['口播', '特写', '户外', '室内', '夜景'].slice(0, 1 + (i % 3)),
      updatedAt: ['刚刚','10 分钟前','1 小时前','今天 08:12','昨天','3 天前'][i % 6],
      thumb: `https://picsum.photos/seed/reels-${i}/280/160`,
    })
  }
  return arr
}
```

- [ ] **Step 4.2: 提交**

```bash
git add docs/prototype/scripts/mock-data.js
git commit -m "fe: 原型 mock 数据全量填充"
```

---

## Task 5: 仪表盘视图(含 Chart.js 真图)

**参考源:** `reels-studio-web/src/views/dashboard/DashboardPage.vue`

**Files:**
- Modify: `docs/prototype/index.html` (追加 Chart.js CDN + `view-dashboard` template)
- Modify: `docs/prototype/styles/views.css`
- Create: `docs/prototype/scripts/views/dashboard.js`

**Steps:**

- [ ] **Step 5.1: 在 `</head>` 前追加 Chart.js CDN**

```html
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js"></script>
```

- [ ] **Step 5.2: 追加 view-dashboard template**

```html
<!-- 对应 reels-studio-web/src/views/dashboard/DashboardPage.vue -->
<template id="view-dashboard">
  <div class="view-dashboard">
    <header class="page-header">
      <h1 class="page-title">仪表盘</h1>
      <p class="page-subtitle">今天辛苦了,这是当前工作空间的概览</p>
    </header>

    <section class="stat-grid">
      <div class="stat-card">
        <div class="stat-card__label">素材总数</div>
        <div class="stat-card__value">128</div>
        <div class="stat-card__trend trend--up">↑ 12 本周</div>
      </div>
      <div class="stat-card">
        <div class="stat-card__label">进行中脚本</div>
        <div class="stat-card__value">7</div>
        <div class="stat-card__trend trend--up">↑ 2 本周</div>
      </div>
      <div class="stat-card">
        <div class="stat-card__label">待审片</div>
        <div class="stat-card__value">3</div>
        <div class="stat-card__trend trend--down">↓ 1 今日</div>
      </div>
      <div class="stat-card">
        <div class="stat-card__label">本月成品</div>
        <div class="stat-card__value">18</div>
        <div class="stat-card__trend trend--up">↑ 5 环比</div>
      </div>
    </section>

    <section class="dashboard-row">
      <div class="card chart-card">
        <div class="card__head"><h2>近 14 天素材增长</h2></div>
        <div class="card__body"><canvas id="chart-asset-trend" height="220"></canvas></div>
      </div>
      <div class="card activity-card">
        <div class="card__head"><h2>最近动态</h2></div>
        <ul class="activity-list" id="activity-list"></ul>
      </div>
    </section>

    <section class="dashboard-row">
      <div class="card list-card">
        <div class="card__head"><h2>最近素材</h2><a href="#/library" class="link">查看全部</a></div>
        <div class="card__body"><ul class="simple-list" id="recent-assets"></ul></div>
      </div>
      <div class="card list-card">
        <div class="card__head"><h2>我的脚本</h2><a href="#/script" class="link">查看全部</a></div>
        <div class="card__body"><ul class="simple-list" id="recent-scripts"></ul></div>
      </div>
      <div class="card list-card">
        <div class="card__head"><h2>待办审片</h2><a href="#/review" class="link">查看全部</a></div>
        <div class="card__body"><ul class="simple-list" id="recent-reviews"></ul></div>
      </div>
    </section>
  </div>
</template>
```

- [ ] **Step 5.3: views.css 追加仪表盘样式**

```css
.page-header { margin-bottom: var(--s-6); }
.page-title { margin: 0 0 var(--s-1); font-size: 22px; font-weight: 600; }
.page-subtitle { margin: 0; color: var(--c-text-2); }

.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: var(--s-4); margin-bottom: var(--s-6); }
.stat-card { padding: var(--s-5); background: var(--c-surface); border-radius: var(--r-lg); border: 1px solid var(--c-border); }
.stat-card__label { font-size: 13px; color: var(--c-text-2); margin-bottom: var(--s-2); }
.stat-card__value { font-size: 28px; font-weight: 600; }
.stat-card__trend { font-size: 12px; margin-top: var(--s-2); }
.trend--up { color: var(--c-success); }
.trend--down { color: var(--c-danger); }

.card { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); }
.card__head { display: flex; justify-content: space-between; align-items: center; padding: var(--s-4) var(--s-5); border-bottom: 1px solid var(--c-border-soft); }
.card__head h2 { margin: 0; font-size: 15px; font-weight: 600; }
.card__body { padding: var(--s-5); }

.dashboard-row { display: grid; grid-template-columns: 2fr 1fr; gap: var(--s-4); margin-bottom: var(--s-6); }
.dashboard-row:has(.list-card:nth-child(3)) { grid-template-columns: repeat(3, 1fr); }

.activity-list { list-style: none; margin: 0; padding: 0; }
.activity-list li { padding: var(--s-3) var(--s-5); border-bottom: 1px solid var(--c-border-soft); font-size: 13px; }
.activity-list li:last-child { border-bottom: none; }
.activity-list .time { color: var(--c-text-3); margin-left: var(--s-2); }

.simple-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-1); }
.simple-list li { padding: var(--s-2) 0; font-size: 13px; display: flex; justify-content: space-between; align-items: center; gap: var(--s-2); }
.simple-list .meta { color: var(--c-text-3); font-size: 12px; }
```

- [ ] **Step 5.4: 写 dashboard.js**

```javascript
// docs/prototype/scripts/views/dashboard.js
function mountDashboard() {
  // 活动流
  const acts = [
    { text: '李四 创建了脚本 <b>秋季新品口播脚本</b>',        time: '10 分钟前' },
    { text: 'AI 解析完成:<b>618 口播 #001</b>',                time: '35 分钟前' },
    { text: '王五 完成了 <b>618 预热主文案 v3</b> 的初审',     time: '1 小时前'  },
    { text: '新成员 <b>赵六</b> 加入工作区',                     time: '昨天'       },
  ]
  document.getElementById('activity-list').innerHTML =
    acts.map(a => `<li>${a.text} <span class="time">${a.time}</span></li>`).join('')

  // 最近素材
  document.getElementById('recent-assets').innerHTML = Mock.assets.slice(0, 5).map(a => `
    <li><span>${a.title}</span><span class="meta">${a.updatedAt}</span></li>
  `).join('')

  // 最近脚本
  document.getElementById('recent-scripts').innerHTML = Mock.scripts.map(s => `
    <li><span>${s.title}</span><span class="meta">${Mock.scriptStatuses[s.status].label}</span></li>
  `).join('')

  // 待办审片
  document.getElementById('recent-reviews').innerHTML = Mock.reviews.map(r => `
    <li><span>${r.script} · ${r.stage}</span><span class="meta">${r.dueAt}</span></li>
  `).join('')

  // 图表
  const ctx = document.getElementById('chart-asset-trend')
  const labels = Array.from({ length: 14 }, (_, i) => `${i + 1}日`)
  const data   = [12, 18, 15, 24, 22, 28, 32, 30, 35, 40, 38, 44, 42, 48]
  const chart = new Chart(ctx, {
    type: 'line',
    data: { labels, datasets: [{
      data, label: '新增素材',
      borderColor: getComputedStyle(document.documentElement).getPropertyValue('--c-primary').trim(),
      backgroundColor: 'rgba(212,175,55,0.08)',
      tension: 0.35, fill: true, pointRadius: 0,
    }] },
    options: {
      responsive: true, maintainAspectRatio: false,
      plugins: { legend: { display: false } },
      scales: { y: { beginAtZero: true, grid: { color: '#F0F1F3' } }, x: { grid: { display: false } } },
    },
  })

  return () => chart.destroy()
}
```

- [ ] **Step 5.5: app.js 挂载**

```javascript
Router.register('/dashboard', { templateId: 'view-dashboard', nav: 'dashboard', onMount: mountDashboard })
```

同时在 `index.html` 末尾引入 dashboard.js:

```html
<script src="scripts/views/dashboard.js"></script>
```

- [ ] **Step 5.6: 人工验收**

- 登录 → 选工作区 → 自动到仪表盘
- 4 个统计卡片 + 折线图 + 3 列最近列表
- 图表曲线平滑,无警告
- 点"查看全部"跳到对应路由(暂时显示 placeholder)

- [ ] **Step 5.7: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型仪表盘视图 + 图表"
```

---

## Task 6: 通用组件样式(Dialog / Drawer / Popover / Badge / Tag / Toast)

**目标:** 一次性把后续视图需要的所有通用组件样式写好,并实现 `UI.openDialog/closeDialog/openDrawer` 等逻辑。

**Files:**
- Modify: `docs/prototype/styles/components.css`
- Modify: `docs/prototype/scripts/ui.js`
- Modify: `docs/prototype/index.html` (添加 dialog/drawer 容器)

**Steps:**

- [ ] **Step 6.1: 写 components.css**

```css
/* === Badge / Tag / Pill === */
.badge { display: inline-flex; align-items: center; padding: 2px 8px; border-radius: var(--r-sm); font-size: 12px; font-weight: 500; }
.badge--success { background: var(--c-success-bg); color: var(--c-success); }
.badge--warning { background: var(--c-warning-bg); color: var(--c-warning); }
.badge--danger  { background: var(--c-danger-bg);  color: var(--c-danger);  }
.badge--neutral { background: var(--c-surface-2);  color: var(--c-text-2);  }
.badge--info    { background: var(--c-primary-bg); color: var(--c-primary); }

.tag { display: inline-flex; align-items: center; padding: 2px 6px; border: 1px solid var(--c-border); border-radius: var(--r-sm); font-size: 12px; color: var(--c-text-2); }

.pill { display: inline-flex; align-items: center; gap: var(--s-1); padding: 4px 10px; border-radius: 999px; background: var(--c-surface-2); font-size: 12px; }

/* === Dialog === */
.dialog-overlay { position: fixed; inset: 0; background: var(--c-overlay-strong); display: none; z-index: 100; }
.dialog-overlay.is-open { display: grid; place-items: center; animation: fadeIn .15s; }
.dialog {
  background: var(--c-surface);
  border-radius: var(--r-xl);
  width: min(520px, 92vw);
  max-height: 88vh;
  display: flex; flex-direction: column;
  box-shadow: 0 24px 80px rgba(0,0,0,.2);
}
.dialog--lg { width: min(720px, 92vw); }
.dialog--xl { width: min(960px, 96vw); }
.dialog__head { padding: var(--s-5) var(--s-6); border-bottom: 1px solid var(--c-border-soft); display: flex; justify-content: space-between; align-items: center; }
.dialog__head h2 { margin: 0; font-size: 16px; font-weight: 600; }
.dialog__close { font-size: 20px; color: var(--c-text-3); width: 28px; height: 28px; border-radius: var(--r-sm); }
.dialog__close:hover { background: var(--c-surface-2); color: var(--c-text); }
.dialog__body { padding: var(--s-6); overflow: auto; flex: 1; }
.dialog__foot { padding: var(--s-4) var(--s-6); border-top: 1px solid var(--c-border-soft); display: flex; justify-content: flex-end; gap: var(--s-2); }

/* === Drawer === */
.drawer-overlay { position: fixed; inset: 0; background: var(--c-overlay-strong); display: none; z-index: 100; }
.drawer-overlay.is-open { display: block; animation: fadeIn .15s; }
.drawer {
  position: fixed; top: 0; right: 0; bottom: 0;
  width: min(420px, 92vw);
  background: var(--c-surface);
  box-shadow: -12px 0 40px rgba(0,0,0,.1);
  z-index: 101;
  display: none;
  flex-direction: column;
  transform: translateX(100%);
  transition: transform .2s;
}
.drawer.is-open { display: flex; transform: translateX(0); }
.drawer--lg { width: min(520px, 92vw); }
.drawer__head { padding: var(--s-4) var(--s-5); border-bottom: 1px solid var(--c-border-soft); display: flex; justify-content: space-between; align-items: center; }
.drawer__body { padding: var(--s-5); overflow: auto; flex: 1; }

/* === Popover === */
.popover {
  position: absolute;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  box-shadow: 0 8px 28px rgba(0,0,0,.08);
  padding: var(--s-2);
  z-index: 50;
  display: none;
  min-width: 180px;
}
.popover.is-open { display: block; animation: fadeIn .12s; }
.popover__item { display: flex; align-items: center; gap: var(--s-2); padding: var(--s-2) var(--s-3); border-radius: var(--r-sm); cursor: pointer; font-size: 13px; }
.popover__item:hover { background: var(--c-surface-2); }
.popover__sep { height: 1px; background: var(--c-border-soft); margin: var(--s-1) 0; }

/* === Toast === */
.toast { position: fixed; top: 20px; right: 20px; padding: var(--s-3) var(--s-4); background: var(--c-text); color: #fff; border-radius: var(--r-md); box-shadow: 0 8px 24px rgba(0,0,0,.15); z-index: 200; animation: slideInRight .2s; }

/* === Tab === */
.tabs { display: flex; gap: var(--s-1); border-bottom: 1px solid var(--c-border); margin-bottom: var(--s-5); }
.tab { padding: var(--s-2) var(--s-3); border-bottom: 2px solid transparent; margin-bottom: -1px; font-size: 14px; color: var(--c-text-2); cursor: pointer; }
.tab.is-active { color: var(--c-primary); border-color: var(--c-primary); font-weight: 500; }

@keyframes fadeIn { from { opacity: 0 } to { opacity: 1 } }
@keyframes slideInRight { from { transform: translateX(20px); opacity: 0 } to { transform: translateX(0); opacity: 1 } }
```

- [ ] **Step 6.2: 在 index.html 添加 dialog/drawer 容器(body 结尾)**

```html
<div class="dialog-overlay" id="dialog-overlay" onclick="if (event.target === this) UI.closeAllDialogs()"></div>
<div class="drawer-overlay" id="drawer-overlay" onclick="UI.closeAllDrawers()"></div>
```

- [ ] **Step 6.3: 实现 ui.js**

```javascript
const UI = {
  openDialog(id) {
    const tpl = document.getElementById(id)
    if (!tpl) return console.warn('dialog template missing:', id)
    const overlay = document.getElementById('dialog-overlay')
    overlay.innerHTML = ''
    overlay.appendChild(tpl.content.cloneNode(true))
    overlay.classList.add('is-open')
    overlay.dataset.openId = id
    // 执行内联 init 脚本(如果 template 里带 data-init)
    const initName = overlay.querySelector('[data-init]')?.dataset.init
    if (initName && window[initName]) window[initName]()
  },
  closeAllDialogs() {
    const overlay = document.getElementById('dialog-overlay')
    overlay.classList.remove('is-open')
    overlay.innerHTML = ''
  },
  openDrawer(id) {
    const tpl = document.getElementById(id)
    if (!tpl) return console.warn('drawer template missing:', id)
    // 清理旧 drawer
    document.querySelectorAll('.drawer.is-open').forEach(d => d.remove())
    const frag = tpl.content.cloneNode(true)
    document.body.appendChild(frag)
    requestAnimationFrame(() => {
      document.querySelector('.drawer').classList.add('is-open')
      document.getElementById('drawer-overlay').classList.add('is-open')
    })
    const initName = document.querySelector('.drawer [data-init]')?.dataset.init
    if (initName && window[initName]) window[initName]()
  },
  closeAllDrawers() {
    document.querySelectorAll('.drawer').forEach(d => {
      d.classList.remove('is-open')
      setTimeout(() => d.remove(), 200)
    })
    document.getElementById('drawer-overlay').classList.remove('is-open')
  },
  toast(msg) {
    const t = document.createElement('div')
    t.className = 'toast'
    t.textContent = msg
    document.body.appendChild(t)
    setTimeout(() => t.remove(), 2200)
  },
  togglePopover(btn, items) {
    const rect = btn.getBoundingClientRect()
    const existing = document.querySelector('.popover.is-open')
    if (existing) existing.remove()
    const pop = document.createElement('div')
    pop.className = 'popover is-open'
    pop.style.top = (rect.bottom + 6) + 'px'
    pop.style.left = rect.left + 'px'
    pop.innerHTML = items.map(i => i === '-' ? '<div class="popover__sep"></div>' : `<div class="popover__item" onclick="(${i.onClick.toString()})(); document.querySelector('.popover')?.remove()">${i.label}</div>`).join('')
    document.body.appendChild(pop)
    const close = (e) => { if (!pop.contains(e.target)) { pop.remove(); document.removeEventListener('click', close, true) } }
    setTimeout(() => document.addEventListener('click', close, true), 0)
  },
}

// ESC 关闭弹窗
document.addEventListener('keydown', e => {
  if (e.key === 'Escape') { UI.closeAllDialogs(); UI.closeAllDrawers() }
})
```

- [ ] **Step 6.4: 临时验证:给 Dashboard 加一个测试按钮**

在 `view-dashboard` template 的 `.page-header` 里加:

```html
<button class="btn btn--ghost btn--sm" onclick="UI.toast('组件就绪')">测试 Toast</button>
```

- [ ] **Step 6.5: 人工验收**

- 刷新 `#/dashboard`,点测试按钮,右上角弹 Toast
- F12 Console 调 `UI.openDialog('not-exist')` 得到 warn 不报错

- [ ] **Step 6.6: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型通用组件(Dialog/Drawer/Popover/Toast)"
```

---

## Task 7: 素材库视图 + 素材详情抽屉

**参考源:** `reels-studio-web/src/views/library/LibraryPage.vue`, `src/components/library/LibrarySwitcher.vue`, `src/views/asset/AssetDetailPanel.vue`

**Files:**
- Modify: `docs/prototype/index.html` (追加 `view-library`, `drawer-asset-detail` template)
- Modify: `docs/prototype/styles/views.css`
- Create: `docs/prototype/scripts/views/library.js`

**Steps:**

- [ ] **Step 7.1: 追加 view-library template**

```html
<!-- 对应 reels-studio-web/src/views/library/LibraryPage.vue -->
<template id="view-library">
  <div class="view-library">
    <header class="page-header">
      <div class="page-header__left">
        <button class="lib-switcher" onclick="openLibPopover(this)">
          <span class="lib-switcher__name">主素材库</span>
          <span class="lib-switcher__meta">128 条素材</span>
          <span>▾</span>
        </button>
      </div>
      <div class="page-header__right">
        <button class="btn btn--ghost" onclick="UI.openDialog('dialog-url-import')">+ URL 导入</button>
        <button class="btn btn--primary" onclick="UI.openDialog('dialog-batch-upload')">+ 上传素材</button>
      </div>
    </header>

    <div class="library-layout">
      <aside class="folder-tree">
        <div class="folder-tree__head"><h3>文件夹</h3><button class="icon-btn-sm">+</button></div>
        <ul class="folder-list">
          <li class="folder-item is-active"><span class="folder-icon">📁</span>全部<span class="folder-count">128</span></li>
          <li class="folder-item"><span class="folder-icon">📁</span>口播合集<span class="folder-count">24</span></li>
          <li class="folder-item"><span class="folder-icon">📁</span>产品展示<span class="folder-count">18</span>
            <ul class="folder-list folder-list--sub">
              <li class="folder-item"><span class="folder-icon">📁</span>特写镜头<span class="folder-count">7</span></li>
            </ul>
          </li>
          <li class="folder-item"><span class="folder-icon">📁</span>未分类<span class="folder-count">79</span></li>
        </ul>
      </aside>

      <div class="library-main">
        <div class="filter-bar">
          <div class="filter-chips">
            <select class="select-sm" id="filter-type">
              <option value="">全部类型</option>
              <option value="video">视频</option>
              <option value="image">图片</option>
              <option value="audio">音频</option>
            </select>
            <select class="select-sm" id="filter-analysis">
              <option value="">全部分析状态</option>
              <option value="pending">未分析</option>
              <option value="parsing">分析中</option>
              <option value="success">已完成</option>
              <option value="failed">失败</option>
            </select>
            <input class="input input--sm" id="filter-search" placeholder="搜索素材名...">
          </div>
          <div class="filter-actions">
            <label class="checkbox"><input type="checkbox" id="select-all">全选</label>
            <div class="selected-actions" id="selected-actions" hidden>
              已选 <b id="selected-count">0</b> 项
              <button class="btn btn--ghost btn--sm" onclick="UI.openDialog('dialog-batch-tag')">批量打标</button>
              <button class="btn btn--ghost btn--sm" onclick="UI.openDialog('dialog-ai-parse')">AI 解析</button>
              <button class="btn btn--ghost btn--sm" onclick="UI.openDialog('dialog-refer-script')">关联脚本</button>
            </div>
          </div>
        </div>

        <div class="asset-grid" id="asset-grid"></div>
        <div class="empty-state" id="asset-empty" hidden>
          <div class="empty-state__icon">📦</div>
          <div class="empty-state__title">没有找到匹配的素材</div>
          <div class="empty-state__subtitle">试着调整筛选条件,或上传新素材</div>
        </div>
      </div>
    </div>
  </div>
</template>

<!-- 对应 reels-studio-web/src/views/asset/AssetDetailPanel.vue -->
<template id="drawer-asset-detail">
  <aside class="drawer drawer--lg">
    <div class="drawer__head">
      <div>
        <h2 id="ad-title">素材详情</h2>
        <div class="drawer__subtitle" id="ad-meta"></div>
      </div>
      <button class="dialog__close" onclick="UI.closeAllDrawers()">×</button>
    </div>
    <div class="drawer__body">
      <div class="asset-preview" id="ad-preview"></div>
      <div class="tabs">
        <div class="tab is-active" data-tab="info">基本信息</div>
        <div class="tab" data-tab="p0">P0 · 技术元数据</div>
        <div class="tab" data-tab="p1">P1 · 口播稿</div>
        <div class="tab" data-tab="p2">P2 · AI 摘要</div>
        <div class="tab" data-tab="breakdown">拉片爆点</div>
      </div>
      <div class="tab-panel" id="ad-panel"></div>
    </div>
  </aside>
</template>
```

- [ ] **Step 7.2: views.css 追加样式**

```css
/* === 素材库 === */
.page-header { display: flex; justify-content: space-between; align-items: center; }
.page-header__right { display: flex; gap: var(--s-2); }

.lib-switcher { display: flex; align-items: center; gap: var(--s-2); padding: var(--s-2) var(--s-3); border-radius: var(--r-md); background: var(--c-surface); border: 1px solid var(--c-border); }
.lib-switcher:hover { border-color: var(--c-primary); }
.lib-switcher__name { font-weight: 600; font-size: 16px; }
.lib-switcher__meta { font-size: 12px; color: var(--c-text-3); }

.library-layout { display: grid; grid-template-columns: 220px 1fr; gap: var(--s-5); }

.folder-tree { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); padding: var(--s-3); height: fit-content; }
.folder-tree__head { display: flex; justify-content: space-between; align-items: center; padding: 0 var(--s-2) var(--s-2); }
.folder-tree__head h3 { margin: 0; font-size: 13px; color: var(--c-text-2); }
.icon-btn-sm { width: 24px; height: 24px; border-radius: var(--r-sm); color: var(--c-text-2); }
.icon-btn-sm:hover { background: var(--c-surface-2); }
.folder-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 2px; }
.folder-list--sub { padding-left: var(--s-4); margin-top: 2px; }
.folder-item { display: flex; align-items: center; gap: var(--s-2); padding: var(--s-2); border-radius: var(--r-sm); font-size: 13px; cursor: pointer; }
.folder-item:hover { background: var(--c-surface-2); }
.folder-item.is-active { background: var(--c-primary-bg); color: var(--c-primary); font-weight: 500; }
.folder-count { margin-left: auto; color: var(--c-text-3); font-size: 12px; }

.filter-bar { display: flex; justify-content: space-between; align-items: center; margin-bottom: var(--s-4); }
.filter-chips { display: flex; gap: var(--s-2); align-items: center; }
.filter-actions { display: flex; gap: var(--s-3); align-items: center; }
.select-sm, .input--sm { height: 32px; padding: 0 var(--s-2); border: 1px solid var(--c-border); border-radius: var(--r-md); background: var(--c-surface); font-size: 13px; }
.select-sm:focus, .input--sm:focus { outline: none; border-color: var(--c-primary); }
.input--sm { width: 200px; }
.selected-actions { display: flex; gap: var(--s-1); align-items: center; padding: var(--s-1) var(--s-3); background: var(--c-primary-bg); border-radius: var(--r-md); font-size: 13px; color: var(--c-primary); }

.asset-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: var(--s-3); }
.asset-card { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-md); overflow: hidden; cursor: pointer; transition: border-color .15s, transform .15s; }
.asset-card:hover { border-color: var(--c-primary); }
.asset-card.is-selected { border-color: var(--c-primary); box-shadow: 0 0 0 2px var(--c-primary-bg); }
.asset-card__thumb { aspect-ratio: 16/9; background: var(--c-surface-2); position: relative; }
.asset-card__thumb img { width: 100%; height: 100%; object-fit: cover; }
.asset-card__duration { position: absolute; bottom: 6px; right: 6px; padding: 2px 6px; background: rgba(0,0,0,.6); color: #fff; border-radius: var(--r-sm); font-size: 11px; }
.asset-card__check { position: absolute; top: 6px; left: 6px; width: 18px; height: 18px; border-radius: 50%; background: rgba(0,0,0,.4); border: 2px solid #fff; }
.asset-card.is-selected .asset-card__check { background: var(--c-primary); }
.asset-card__info { padding: var(--s-2) var(--s-3); }
.asset-card__title { font-size: 13px; margin-bottom: 2px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.asset-card__meta { display: flex; justify-content: space-between; align-items: center; font-size: 11px; color: var(--c-text-3); }

.empty-state { padding: 80px var(--s-6); text-align: center; }
.empty-state__icon { font-size: 48px; margin-bottom: var(--s-3); opacity: .4; }
.empty-state__title { font-size: 15px; font-weight: 500; margin-bottom: var(--s-1); }
.empty-state__subtitle { color: var(--c-text-3); font-size: 13px; }

.asset-preview { aspect-ratio: 16/9; background: var(--c-surface-2); border-radius: var(--r-md); margin-bottom: var(--s-4); display: grid; place-items: center; color: var(--c-text-3); }
.drawer__subtitle { font-size: 12px; color: var(--c-text-3); margin-top: 2px; }
.tab-panel { margin-top: var(--s-4); }
.kv-row { display: grid; grid-template-columns: 120px 1fr; padding: var(--s-2) 0; border-bottom: 1px solid var(--c-border-soft); font-size: 13px; }
.kv-row .kv-k { color: var(--c-text-2); }
```

- [ ] **Step 7.3: 写 library.js**

```javascript
// docs/prototype/scripts/views/library.js
function mountLibrary() {
  const grid = document.getElementById('asset-grid')
  const empty = document.getElementById('asset-empty')
  const typeSel = document.getElementById('filter-type')
  const anaSel  = document.getElementById('filter-analysis')
  const searchInput = document.getElementById('filter-search')
  const selectAll = document.getElementById('select-all')
  const selectedActions = document.getElementById('selected-actions')
  const selectedCount = document.getElementById('selected-count')
  const state = { selected: new Set(), filter: { type: '', ana: '', q: '' } }

  function render() {
    const list = Mock.assets.filter(a =>
      (!state.filter.type || a.type === state.filter.type) &&
      (!state.filter.ana  || a.analysisStatus === state.filter.ana) &&
      (!state.filter.q    || a.title.toLowerCase().includes(state.filter.q.toLowerCase()))
    )
    if (list.length === 0) {
      grid.hidden = true; empty.hidden = false; return
    }
    grid.hidden = false; empty.hidden = true
    grid.innerHTML = list.map(a => {
      const stBadge = {
        pending:  { cls: 'badge--neutral', text: '未分析' },
        parsing:  { cls: 'badge--warning', text: '分析中' },
        success:  { cls: 'badge--success', text: '已完成' },
        failed:   { cls: 'badge--danger',  text: '失败'   },
      }[a.analysisStatus]
      return `
        <div class="asset-card ${state.selected.has(a.id) ? 'is-selected' : ''}" data-id="${a.id}">
          <div class="asset-card__thumb">
            <img src="${a.thumb}" alt="">
            <span class="asset-card__check" onclick="event.stopPropagation(); toggleSelect('${a.id}')"></span>
            ${a.duration ? `<span class="asset-card__duration">${a.duration}</span>` : ''}
          </div>
          <div class="asset-card__info">
            <div class="asset-card__title">${a.title}</div>
            <div class="asset-card__meta">
              <span class="badge ${stBadge.cls}">${stBadge.text}</span>
              <span>${a.updatedAt}</span>
            </div>
          </div>
        </div>
      `
    }).join('')
    grid.querySelectorAll('.asset-card').forEach(card => {
      card.addEventListener('click', () => openAssetDetail(card.dataset.id))
    })
  }

  window.toggleSelect = function(id) {
    if (state.selected.has(id)) state.selected.delete(id); else state.selected.add(id)
    render()
    selectedCount.textContent = state.selected.size
    selectedActions.hidden = state.selected.size === 0
  }

  window.openAssetDetail = function(id) {
    const a = Mock.assets.find(x => x.id === id)
    UI.openDrawer('drawer-asset-detail')
    setTimeout(() => {
      document.getElementById('ad-title').textContent = a.title
      document.getElementById('ad-meta').textContent = `${a.type.toUpperCase()} · ${a.duration || '—'} · ${a.updatedAt}`
      document.getElementById('ad-preview').innerHTML = `<img src="${a.thumb}" style="width:100%;height:100%;object-fit:cover;border-radius:var(--r-md)">`
      const panel = document.getElementById('ad-panel')
      const renderTab = (key) => {
        if (key === 'info') {
          panel.innerHTML = [
            ['标题', a.title], ['类型', a.type], ['时长', a.duration || '—'],
            ['分析状态', a.analysisStatus], ['审核状态', a.reviewStatus],
            ['标签', a.tags.map(t => `<span class="tag">${t}</span>`).join(' ')],
          ].map(([k, v]) => `<div class="kv-row"><span class="kv-k">${k}</span><span>${v}</span></div>`).join('')
        } else if (key === 'p0') {
          panel.innerHTML = `<div class="kv-row"><span class="kv-k">分辨率</span><span>1920 × 1080</span></div>
          <div class="kv-row"><span class="kv-k">帧率</span><span>30 fps</span></div>
          <div class="kv-row"><span class="kv-k">编码</span><span>H.264 / AAC</span></div>
          <div class="kv-row"><span class="kv-k">文件大小</span><span>42.3 MB</span></div>`
        } else if (key === 'p1') {
          panel.innerHTML = `<div style="padding:var(--s-3);background:var(--c-surface-2);border-radius:var(--r-md);font-size:13px;line-height:1.8">这款新品采用了最新的工艺,在保持原有品质的基础上,价格下调了 30%。现在下单还可以享受限时赠品...</div>`
        } else if (key === 'p2') {
          panel.innerHTML = `<div style="font-size:13px;line-height:1.8"><b>主题:</b> 新品促销口播<br><b>情绪:</b> 热情、激励<br><b>关键词:</b> 新品 / 限时 / 赠品 / 30% 折扣<br><b>适用场景:</b> 618 预热、秋季大促</div>`
        } else if (key === 'breakdown') {
          panel.innerHTML = Mock.hotspots.map(h => `<div class="kv-row"><span class="kv-k">${h.timecode}</span><span><span class="badge badge--info">Lv.${h.level}</span> ${h.content}</span></div>`).join('')
        }
      }
      renderTab('info')
      document.querySelectorAll('.drawer .tab').forEach(t => {
        t.addEventListener('click', () => {
          document.querySelectorAll('.drawer .tab').forEach(x => x.classList.remove('is-active'))
          t.classList.add('is-active')
          renderTab(t.dataset.tab)
        })
      })
    }, 50)
  }

  typeSel.addEventListener('change', e => { state.filter.type = e.target.value; render() })
  anaSel.addEventListener('change',  e => { state.filter.ana  = e.target.value; render() })
  searchInput.addEventListener('input', e => { state.filter.q = e.target.value; render() })
  selectAll.addEventListener('change', e => {
    if (e.target.checked) Mock.assets.forEach(a => state.selected.add(a.id))
    else state.selected.clear()
    render()
    selectedCount.textContent = state.selected.size
    selectedActions.hidden = state.selected.size === 0
  })

  render()
}

function openLibPopover(btn) {
  UI.togglePopover(btn, Mock.libraries.map(l => ({
    label: `${l.name}  ${l.assetCount} 条`,
    onClick: () => UI.toast(`切换到 ${l.name}`),
  })))
}
```

- [ ] **Step 7.4: 注册路由 + 引脚本**

`index.html` 追加 `<script src="scripts/views/library.js"></script>`

`app.js` 追加:
```javascript
Router.register('/library', { templateId: 'view-library', nav: 'library', onMount: mountLibrary })
```

- [ ] **Step 7.5: 人工验收**

- `#/library` 显示文件夹树 + 6 列素材网格 + 筛选栏
- 类型/状态筛选下拉切换后网格实时更新
- 搜索框输入过滤
- 点素材卡打开右侧抽屉,顶部 tab 可切换 5 个面板
- 勾选多个素材,显示已选行动条
- 点"全部清空"(×) 关闭抽屉

- [ ] **Step 7.6: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型素材库视图 + 素材详情抽屉"
```

---

## Task 8: 素材库相关 4 个弹窗(URL 导入 / 批量上传 / AI 解析 / 批量打标)

**参考源:** `components/library/UrlImportDialog.vue`, `BatchUploadDialog.vue`, `AiParseDialog.vue`, `BatchTagDialog.vue`, `ReferToScriptDialog.vue`

**Files:**
- Modify: `docs/prototype/index.html` (追加 5 个 dialog template)

**Steps:**

- [ ] **Step 8.1: 追加 URL 导入 dialog**

```html
<!-- 对应 components/library/UrlImportDialog.vue -->
<template id="dialog-url-import">
  <div class="dialog">
    <div class="dialog__head"><h2>URL 导入素材</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <p class="help-text">支持 抖音 / 小红书 / B 站 / YouTube 等主流平台视频链接。粘贴链接后自动识别平台。</p>
      <label class="field">
        <span class="field__label">视频链接</span>
        <textarea class="textarea" rows="5" placeholder="一行一个 URL,支持批量导入"></textarea>
      </label>
      <label class="field">
        <span class="field__label">保存到文件夹</span>
        <select class="input"><option>未分类</option><option>口播合集</option><option>产品展示</option></select>
      </label>
      <label class="checkbox"><input type="checkbox" checked> 导入后立即运行 P0 技术分析</label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('已添加 3 条导入任务')">开始导入</button>
    </div>
  </div>
</template>
```

- [ ] **Step 8.2: 追加批量上传 dialog**

```html
<!-- 对应 components/library/BatchUploadDialog.vue -->
<template id="dialog-batch-upload">
  <div class="dialog dialog--lg">
    <div class="dialog__head"><h2>批量上传素材</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <div class="uploader-dropzone">
        <div class="uploader-dropzone__icon">⇪</div>
        <div>拖拽文件到此处,或 <a class="link" href="#">点击选择</a></div>
        <div class="help-text">支持 MP4 / MOV / JPG / PNG / WAV,单文件不超过 500MB</div>
      </div>
      <div class="upload-list">
        <div class="upload-item">
          <div class="upload-item__info"><b>新品口播 #001.mp4</b><span class="meta">42.3 MB</span></div>
          <div class="upload-item__bar"><div class="upload-item__fill" style="width:72%"></div></div>
          <div class="upload-item__status">72%</div>
        </div>
        <div class="upload-item">
          <div class="upload-item__info"><b>产品特写 #012.mp4</b><span class="meta">128 MB</span></div>
          <div class="upload-item__bar"><div class="upload-item__fill" style="width:100%;background:var(--c-success)"></div></div>
          <div class="upload-item__status">✓ 完成</div>
        </div>
        <div class="upload-item">
          <div class="upload-item__info"><b>空镜 #004.mp4</b><span class="meta">等待中</span></div>
          <div class="upload-item__bar"><div class="upload-item__fill" style="width:0%"></div></div>
          <div class="upload-item__status">排队</div>
        </div>
      </div>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">关闭</button>
    </div>
  </div>
</template>
```

- [ ] **Step 8.3: 追加 AI 解析 dialog**

```html
<!-- 对应 components/AiParseDialog.vue -->
<template id="dialog-ai-parse">
  <div class="dialog dialog--lg">
    <div class="dialog__head"><h2>AI 解析</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <p class="help-text">已选中 <b>3</b> 条素材。解析将调用通义千问 VL API,按选择的轨道计费。</p>
      <div class="parse-tracks">
        <label class="parse-track">
          <input type="checkbox" checked disabled>
          <div><b>P0 · 技术元数据</b><div class="help-text">ffprobe + 缩略图,已自动完成,免费</div></div>
        </label>
        <label class="parse-track">
          <input type="checkbox" checked>
          <div><b>P1 · 口播稿提取</b><div class="help-text">ASR 转写 + 语义分段,每分钟 ¥0.3</div></div>
        </label>
        <label class="parse-track">
          <input type="checkbox">
          <div><b>P2 · 画面 AI 摘要</b><div class="help-text">VL 理解 + 主题/情绪/关键词,每秒 ¥0.1</div></div>
        </label>
        <label class="parse-track">
          <input type="checkbox">
          <div><b>拉片爆点分析</b><div class="help-text">关键帧打点 + 爆点类型识别,每条 ¥1.5</div></div>
        </label>
      </div>
      <div class="parse-total">预计费用:<b>¥ 4.50</b></div>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('已启动 3 条解析任务')">开始解析</button>
    </div>
  </div>
</template>
```

- [ ] **Step 8.4: 追加批量打标 dialog**

```html
<!-- 对应 components/library/BatchTagDialog.vue -->
<template id="dialog-batch-tag">
  <div class="dialog">
    <div class="dialog__head"><h2>批量打标</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <p class="help-text">为已选中的 <b>3</b> 条素材添加标签</p>
      <label class="field"><span class="field__label">新增标签</span>
        <input class="input" placeholder="输入标签名,按回车添加">
      </label>
      <div style="margin-top:var(--s-3)">
        <div class="field__label">常用标签</div>
        <div class="tag-pool">
          <span class="tag tag--selectable">口播</span>
          <span class="tag tag--selectable">特写</span>
          <span class="tag tag--selectable">空镜</span>
          <span class="tag tag--selectable">户外</span>
          <span class="tag tag--selectable">室内</span>
          <span class="tag tag--selectable">夜景</span>
        </div>
      </div>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('已为 3 条素材添加标签')">保存</button>
    </div>
  </div>
</template>
```

- [ ] **Step 8.5: 追加关联脚本 dialog**

```html
<!-- 对应 components/library/ReferToScriptDialog.vue -->
<template id="dialog-refer-script">
  <div class="dialog">
    <div class="dialog__head"><h2>关联到脚本</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">选择脚本</span>
        <select class="input">
          <option>618 预热主文案 v3</option>
          <option>秋季新品口播脚本</option>
          <option>品牌故事 60s</option>
        </select>
      </label>
      <label class="field"><span class="field__label">插入到分镜</span>
        <select class="input"><option>第 3 场</option><option>第 5 场</option><option>片尾</option></select>
      </label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('已关联 3 条素材到脚本')">关联</button>
    </div>
  </div>
</template>
```

- [ ] **Step 8.6: components.css 补充 dialog 内专用样式**

```css
.help-text { color: var(--c-text-2); font-size: 13px; margin: 0 0 var(--s-3); }
.textarea { width: 100%; padding: var(--s-2) var(--s-3); border: 1px solid var(--c-border); border-radius: var(--r-md); font-family: inherit; resize: vertical; }
.textarea:focus { outline: none; border-color: var(--c-primary); }

.uploader-dropzone { border: 2px dashed var(--c-border-2); border-radius: var(--r-md); padding: var(--s-8); text-align: center; margin-bottom: var(--s-4); }
.uploader-dropzone__icon { font-size: 36px; opacity: .4; margin-bottom: var(--s-2); }

.upload-list { display: flex; flex-direction: column; gap: var(--s-2); }
.upload-item { display: grid; grid-template-columns: 1fr 240px 60px; gap: var(--s-3); align-items: center; padding: var(--s-2) var(--s-3); border: 1px solid var(--c-border); border-radius: var(--r-md); }
.upload-item__info { display: flex; flex-direction: column; gap: 2px; }
.upload-item__info .meta { font-size: 12px; color: var(--c-text-3); }
.upload-item__bar { height: 6px; background: var(--c-surface-2); border-radius: 3px; overflow: hidden; }
.upload-item__fill { height: 100%; background: var(--c-primary); transition: width .2s; }
.upload-item__status { font-size: 12px; color: var(--c-text-2); text-align: right; }

.parse-tracks { display: flex; flex-direction: column; gap: var(--s-2); margin-bottom: var(--s-4); }
.parse-track { display: flex; gap: var(--s-3); padding: var(--s-3); border: 1px solid var(--c-border); border-radius: var(--r-md); cursor: pointer; }
.parse-track:hover { border-color: var(--c-primary); }
.parse-track input { margin-top: 4px; }
.parse-total { padding: var(--s-3); background: var(--c-primary-bg); border-radius: var(--r-md); text-align: right; font-size: 14px; }

.tag-pool { display: flex; flex-wrap: wrap; gap: var(--s-1); margin-top: var(--s-2); }
.tag--selectable { cursor: pointer; transition: background .15s; }
.tag--selectable:hover { background: var(--c-primary-bg); border-color: var(--c-primary); color: var(--c-primary); }
```

- [ ] **Step 8.7: 人工验收**

从 `#/library` 依次打开 5 个弹窗,每个弹窗:
- 打开动画正常(淡入)
- 点遮罩 / 点 × / 按 ESC 关闭
- 点主按钮弹 Toast 并关闭弹窗
- 样式符合苹果 HIG 白卡片风格

- [ ] **Step 8.8: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型素材库相关 5 个弹窗"
```

---

## Task 9: 脚本列表 + 脚本编辑器占位 + 只读查看器占位

**参考源:** `src/views/script/ScriptPage.vue`, `ScriptEditorPage.vue`, `ScriptViewerPage.vue`, `CreateScriptDialog.vue`, `AiGenerateScriptDialog.vue`

**关键决策:** TipTap 分镜编辑器用 **PNG 截图占位** + 详细说明浮层。不真做编辑器。

**Files:**
- Modify: `docs/prototype/index.html` (5 个 template)
- Modify: `docs/prototype/styles/views.css`
- Create: `docs/prototype/scripts/views/script.js`
- 需要准备 `docs/prototype/placeholders/tiptap-editor.png`(用户自备或用临时占位图)

**Steps:**

- [ ] **Step 9.1: 先用占位图(临时方案)**

在 `placeholders/` 下放一个临时占位,后续替换为真截图:
```html
<img src="https://via.placeholder.com/1200x700/F5F5F7/86868B?text=TipTap+Storyboard+Editor+(placeholder)" ...>
```

实际落地时用 gstack /browse 打开真项目编辑器页面截图,存为 `placeholders/tiptap-editor.png`。

- [ ] **Step 9.2: 追加 view-script template**

```html
<!-- 对应 src/views/script/ScriptPage.vue -->
<template id="view-script">
  <div class="view-script">
    <header class="page-header">
      <div><h1 class="page-title">脚本</h1><p class="page-subtitle">所有分镜脚本的中央集市</p></div>
      <div class="page-header__right">
        <button class="btn btn--ghost" onclick="UI.openDialog('dialog-ai-generate-script')">✨ AI 生成</button>
        <button class="btn btn--primary" onclick="UI.openDialog('dialog-create-script')">+ 新建脚本</button>
      </div>
    </header>

    <div class="filter-bar">
      <div class="filter-chips">
        <select class="select-sm"><option>全部状态</option><option>草稿</option><option>审片中</option><option>已通过</option></select>
        <select class="select-sm"><option>全部作者</option><option>张三</option><option>李四</option></select>
        <input class="input input--sm" placeholder="搜索标题...">
      </div>
    </div>

    <table class="data-table">
      <thead>
        <tr>
          <th>标题</th><th>状态</th><th>分镜数</th><th>作者</th><th>更新时间</th><th></th>
        </tr>
      </thead>
      <tbody id="script-list-body"></tbody>
    </table>
  </div>
</template>
```

- [ ] **Step 9.3: 追加 view-script-editor template**

```html
<!-- 对应 src/views/script/ScriptEditorPage.vue -->
<template id="view-script-editor">
  <div class="view-script-editor">
    <header class="editor-head">
      <div class="editor-head__left">
        <a href="#/script" class="icon-btn">←</a>
        <input class="editor-title" value="618 预热主文案 v3">
        <span class="badge badge--neutral">草稿</span>
      </div>
      <div class="editor-head__right">
        <button class="btn btn--ghost btn--sm">历史版本</button>
        <button class="btn btn--ghost btn--sm" onclick="UI.openDialog('dialog-submit-review')">提交审片</button>
        <button class="btn btn--primary btn--sm">保存</button>
      </div>
    </header>

    <div class="editor-layout">
      <aside class="storyboard-rail">
        <div class="rail__head"><h3>分镜</h3><span class="badge badge--neutral">8</span></div>
        <ul class="scene-list">
          <li class="scene-item is-active"><div class="scene-item__index">01</div><div class="scene-item__content"><b>开场悬念</b><span class="meta">00:00 - 00:03</span></div></li>
          <li class="scene-item"><div class="scene-item__index">02</div><div class="scene-item__content"><b>问题引入</b><span class="meta">00:03 - 00:10</span></div></li>
          <li class="scene-item"><div class="scene-item__index">03</div><div class="scene-item__content"><b>产品登场</b><span class="meta">00:10 - 00:18</span></div></li>
          <li class="scene-item"><div class="scene-item__index">04</div><div class="scene-item__content"><b>卖点展开</b><span class="meta">00:18 - 00:35</span></div></li>
          <li class="scene-item"><div class="scene-item__index">05</div><div class="scene-item__content"><b>价格优势</b><span class="meta">00:35 - 00:45</span></div></li>
          <li class="scene-item"><div class="scene-item__index">06</div><div class="scene-item__content"><b>使用场景</b><span class="meta">00:45 - 00:52</span></div></li>
          <li class="scene-item"><div class="scene-item__index">07</div><div class="scene-item__content"><b>结尾 CTA</b><span class="meta">00:52 - 00:58</span></div></li>
          <li class="scene-item scene-item--add"><button class="btn btn--ghost btn--sm btn--block">+ 新增分镜</button></li>
        </ul>
      </aside>

      <div class="editor-canvas">
        <div class="placeholder-panel">
          <img src="placeholders/tiptap-editor.png" alt="TipTap 分镜编辑器占位图" class="placeholder-panel__img">
          <div class="placeholder-panel__note">
            <b>此处为 TipTap 分镜脚本编辑器</b><br>
            对应: <code>src/views/script/editor/ScriptEditorCore.vue</code><br>
            包含: 分镜卡片节点 + 素材引用节点 + 配音字幕轨 + 底部状态栏
          </div>
        </div>
      </div>

      <aside class="context-drawer" id="context-drawer-inner">
        <div class="rail__head"><h3>上下文</h3><button class="icon-btn-sm">×</button></div>
        <div class="tabs">
          <div class="tab is-active">关联素材</div>
          <div class="tab">改写建议</div>
          <div class="tab">评论 3</div>
        </div>
        <ul class="asset-ref-list">
          <li class="asset-ref"><img src="https://picsum.photos/seed/r1/80/50"><div><b>新品特写 #001</b><span class="meta">video · 00:24</span></div></li>
          <li class="asset-ref"><img src="https://picsum.photos/seed/r2/80/50"><div><b>口播片段 #008</b><span class="meta">audio · 00:12</span></div></li>
        </ul>
      </aside>
    </div>

    <footer class="editor-status-bar">
      <span>字数 <b>348</b></span>
      <span>预估时长 <b>00:58</b></span>
      <span>最后保存 <b>3 分钟前</b> · 自动保存已开启</span>
      <span class="status-bar__right">视角:剪辑师</span>
    </footer>
  </div>
</template>
```

- [ ] **Step 9.4: 追加 view-script-view(只读查看器)**

```html
<!-- 对应 src/views/script/ScriptViewerPage.vue -->
<template id="view-script-view">
  <div class="view-script-view">
    <header class="page-header">
      <div>
        <a href="#/script" class="link-muted">← 返回脚本列表</a>
        <h1 class="page-title">618 预热主文案 v3 <span class="badge badge--warning">审片中</span></h1>
        <p class="page-subtitle">只读模式 · 你是审片人</p>
      </div>
      <div class="page-header__right">
        <button class="btn btn--ghost">添加评论</button>
        <button class="btn btn--primary">通过审核</button>
      </div>
    </header>
    <div class="placeholder-panel placeholder-panel--tall">
      <img src="placeholders/tiptap-editor.png" alt="只读分镜查看器占位图">
      <div class="placeholder-panel__note">
        <b>只读分镜查看器</b><br>
        对应: <code>src/views/script/ScriptViewerPage.vue</code><br>
        审片人视角:不能编辑内容,但能选中文字添加评论/批注
      </div>
    </div>
  </div>
</template>
```

- [ ] **Step 9.5: 追加 2 个 dialog(新建脚本 / AI 生成脚本)**

```html
<!-- 对应 src/views/script/CreateScriptDialog.vue -->
<template id="dialog-create-script">
  <div class="dialog">
    <div class="dialog__head"><h2>新建脚本</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">脚本标题</span><input class="input" placeholder="例:618 预热主文案 v1"></label>
      <label class="field"><span class="field__label">模板</span>
        <select class="input"><option>空白脚本</option><option>短视频口播(60s)</option><option>产品展示(30s)</option><option>品牌故事(90s)</option></select>
      </label>
      <label class="field"><span class="field__label">描述(可选)</span>
        <textarea class="textarea" rows="3" placeholder="这个脚本用于..."></textarea>
      </label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); location.hash = '#/script/editor/s-new'">创建并进入编辑</button>
    </div>
  </div>
</template>

<!-- 对应 src/views/script/AiGenerateScriptDialog.vue -->
<template id="dialog-ai-generate-script">
  <div class="dialog dialog--lg">
    <div class="dialog__head"><h2>✨ AI 生成脚本</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">主题 / 产品</span><input class="input" placeholder="例:新款降噪耳机"></label>
      <label class="field"><span class="field__label">目标平台</span>
        <div class="pill-group">
          <label class="pill-radio"><input type="radio" name="plat" checked>抖音横版</label>
          <label class="pill-radio"><input type="radio" name="plat">小红书竖版</label>
          <label class="pill-radio"><input type="radio" name="plat">视频号</label>
          <label class="pill-radio"><input type="radio" name="plat">B 站</label>
        </div>
      </label>
      <label class="field"><span class="field__label">时长</span>
        <div class="pill-group">
          <label class="pill-radio"><input type="radio" name="dur">15s</label>
          <label class="pill-radio"><input type="radio" name="dur" checked>30s</label>
          <label class="pill-radio"><input type="radio" name="dur">60s</label>
          <label class="pill-radio"><input type="radio" name="dur">90s</label>
        </div>
      </label>
      <label class="field"><span class="field__label">关键信息(每行一条)</span>
        <textarea class="textarea" rows="4" placeholder="主打:主动降噪&#10;价格:599&#10;限时赠品:收纳盒"></textarea>
      </label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('正在生成,约需 15 秒...')">生成脚本</button>
    </div>
  </div>
</template>
```

- [ ] **Step 9.6: views.css 追加样式**

```css
/* === 脚本列表表格 === */
.data-table { width: 100%; background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); overflow: hidden; border-collapse: collapse; }
.data-table th, .data-table td { padding: var(--s-3) var(--s-5); text-align: left; font-size: 13px; border-bottom: 1px solid var(--c-border-soft); }
.data-table th { font-weight: 600; color: var(--c-text-2); background: var(--c-surface-2); font-size: 12px; }
.data-table tbody tr { cursor: pointer; }
.data-table tbody tr:hover { background: var(--c-surface-2); }
.data-table tbody tr:last-child td { border-bottom: none; }

/* === 脚本编辑器 === */
.view-script-editor { display: grid; grid-template-rows: 52px 1fr 32px; height: calc(100vh - 56px); margin: calc(var(--s-6) * -1); }
.editor-head { display: flex; justify-content: space-between; align-items: center; padding: 0 var(--s-5); background: var(--c-surface); border-bottom: 1px solid var(--c-border); gap: var(--s-3); }
.editor-head__left { display: flex; align-items: center; gap: var(--s-3); }
.editor-head__right { display: flex; gap: var(--s-2); }
.editor-title { font-size: 15px; font-weight: 600; padding: var(--s-1) var(--s-2); border: 1px solid transparent; border-radius: var(--r-sm); min-width: 260px; }
.editor-title:hover, .editor-title:focus { border-color: var(--c-border); background: var(--c-surface-2); outline: none; }

.editor-layout { display: grid; grid-template-columns: 260px 1fr 320px; min-height: 0; }
.storyboard-rail, .context-drawer { background: var(--c-surface); border-right: 1px solid var(--c-border); padding: var(--s-3); overflow: auto; }
.context-drawer { border-right: none; border-left: 1px solid var(--c-border); }
.rail__head { display: flex; justify-content: space-between; align-items: center; padding: 0 var(--s-1) var(--s-3); }
.rail__head h3 { margin: 0; font-size: 13px; color: var(--c-text-2); }

.scene-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-1); }
.scene-item { display: grid; grid-template-columns: 32px 1fr; gap: var(--s-2); padding: var(--s-2); border-radius: var(--r-md); cursor: pointer; align-items: start; }
.scene-item:hover { background: var(--c-surface-2); }
.scene-item.is-active { background: var(--c-primary-bg); }
.scene-item__index { width: 28px; height: 28px; border-radius: var(--r-sm); background: var(--c-text); color: #fff; display: grid; place-items: center; font-size: 12px; font-weight: 600; }
.scene-item.is-active .scene-item__index { background: var(--c-primary); }
.scene-item__content { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.scene-item__content b { font-size: 13px; }
.scene-item__content .meta { font-size: 11px; color: var(--c-text-3); }
.scene-item--add { padding: 0; }

.editor-canvas { overflow: auto; padding: var(--s-5); background: var(--c-bg); }

.placeholder-panel { position: relative; background: var(--c-surface); border: 1px dashed var(--c-border-2); border-radius: var(--r-md); overflow: hidden; }
.placeholder-panel--tall { min-height: 560px; }
.placeholder-panel__img { width: 100%; display: block; opacity: .7; }
.placeholder-panel__note { position: absolute; bottom: var(--s-3); left: var(--s-3); padding: var(--s-2) var(--s-3); background: rgba(255,255,255,.95); border: 1px solid var(--c-border); border-radius: var(--r-md); font-size: 12px; line-height: 1.6; max-width: 360px; }
.placeholder-panel__note code { background: var(--c-surface-2); padding: 1px 4px; border-radius: var(--r-sm); font-family: Menlo, Consolas, monospace; }

.asset-ref-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-2); }
.asset-ref { display: grid; grid-template-columns: 80px 1fr; gap: var(--s-2); padding: var(--s-2); border: 1px solid var(--c-border); border-radius: var(--r-md); cursor: pointer; }
.asset-ref:hover { border-color: var(--c-primary); }
.asset-ref img { border-radius: var(--r-sm); }
.asset-ref b { font-size: 13px; }
.asset-ref .meta { font-size: 11px; color: var(--c-text-3); }

.editor-status-bar { display: flex; gap: var(--s-5); align-items: center; padding: 0 var(--s-5); background: var(--c-surface-2); border-top: 1px solid var(--c-border); font-size: 12px; color: var(--c-text-2); }
.editor-status-bar .status-bar__right { margin-left: auto; }

.pill-group { display: flex; flex-wrap: wrap; gap: var(--s-2); }
.pill-radio { position: relative; padding: var(--s-1) var(--s-3); border: 1px solid var(--c-border); border-radius: 999px; cursor: pointer; font-size: 13px; }
.pill-radio:has(input:checked) { border-color: var(--c-primary); background: var(--c-primary-bg); color: var(--c-primary); }
.pill-radio input { position: absolute; opacity: 0; pointer-events: none; }
```

- [ ] **Step 9.7: 写 script.js**

```javascript
// docs/prototype/scripts/views/script.js
function mountScriptList() {
  document.getElementById('script-list-body').innerHTML = Mock.scripts.map(s => {
    const st = Mock.scriptStatuses[s.status]
    return `<tr onclick="location.hash = '#/script/editor/${s.id}'">
      <td><b>${s.title}</b></td>
      <td><span class="badge badge--${st.color}">${st.label}</span></td>
      <td>${s.scenes}</td>
      <td>${s.author}</td>
      <td>${s.updatedAt}</td>
      <td><button class="btn btn--ghost btn--sm" onclick="event.stopPropagation()">⋯</button></td>
    </tr>`
  }).join('')
}

function mountScriptEditor() {/* 静态展示,无需初始化 */}
function mountScriptView() {/* 静态 */}
```

- [ ] **Step 9.8: 注册路由 + 引脚本**

`index.html`:
```html
<script src="scripts/views/script.js"></script>
```

`app.js`:
```javascript
Router.register('/script',             { templateId: 'view-script',        nav: 'script', onMount: mountScriptList })
Router.register('/script/editor/:id',  { templateId: 'view-script-editor', nav: 'script', onMount: mountScriptEditor })
Router.register('/script/view/:id',    { templateId: 'view-script-view',   nav: 'script', onMount: mountScriptView })
```

- [ ] **Step 9.9: 人工验收**

- `#/script` 显示 3 条脚本表格,状态 badge 颜色正确
- 点一行跳到 `#/script/editor/s-1`
- 编辑器页三栏布局:左分镜轨 + 中占位图 + 右上下文
- 顶部工具栏:返回、标题、保存等
- 底部状态栏显示字数/时长
- 点"提交审片"弹对应 dialog(Task 10 做)

- [ ] **Step 9.10: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型脚本列表 + 编辑器占位 + 查看器 + 2 弹窗"
```

---

## Task 10: 审片视图(列表 Kanban + 详情) + 提交审片弹窗

**参考源:** `src/views/review/ReviewPage.vue`, `ReviewDetailPage.vue`, `SubmitReviewDialog.vue`, `FinalReviewBody.vue`

**Files:**
- Modify: `docs/prototype/index.html` (追加 3 个 template)
- Modify: `docs/prototype/styles/views.css`
- Create: `docs/prototype/scripts/views/review.js`

**Steps:**

- [ ] **Step 10.1: 追加 view-review(列表/Kanban 双切换)**

```html
<!-- 对应 src/views/review/ReviewPage.vue -->
<template id="view-review">
  <div class="view-review">
    <header class="page-header">
      <div><h1 class="page-title">审片</h1><p class="page-subtitle">负责审核与反馈</p></div>
      <div class="page-header__right">
        <div class="view-toggle">
          <button class="view-toggle__btn is-active" data-view="kanban">看板</button>
          <button class="view-toggle__btn" data-view="list">列表</button>
        </div>
      </div>
    </header>

    <div class="kanban" id="review-kanban">
      <div class="kanban-col">
        <div class="kanban-col__head"><h3>待我审片</h3><span class="badge badge--warning">1</span></div>
        <div class="kanban-cards">
          <div class="kanban-card" onclick="location.hash = '#/review/r-1'">
            <div class="kanban-card__title">618 预热主文案 v3</div>
            <div class="kanban-card__meta"><span class="badge badge--warning">初审</span><span>今天 18:00</span></div>
            <div class="kanban-card__author"><span class="avatar-xs"></span>李四 提交</div>
          </div>
        </div>
      </div>
      <div class="kanban-col">
        <div class="kanban-col__head"><h3>已提出修改</h3><span class="badge badge--info">1</span></div>
        <div class="kanban-cards">
          <div class="kanban-card" onclick="location.hash = '#/review/r-2'">
            <div class="kanban-card__title">秋季新品口播脚本</div>
            <div class="kanban-card__meta"><span class="badge badge--info">复审</span><span>明天 12:00</span></div>
            <div class="kanban-card__author"><span class="avatar-xs"></span>李四 提交</div>
          </div>
        </div>
      </div>
      <div class="kanban-col">
        <div class="kanban-col__head"><h3>已完成</h3><span class="badge badge--success">1</span></div>
        <div class="kanban-cards">
          <div class="kanban-card" onclick="location.hash = '#/review/r-3'">
            <div class="kanban-card__title">品牌故事 60s</div>
            <div class="kanban-card__meta"><span class="badge badge--success">终审通过</span><span>已完成</span></div>
            <div class="kanban-card__author"><span class="avatar-xs"></span>王五 提交</div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
```

- [ ] **Step 10.2: 追加 view-review-detail**

```html
<!-- 对应 src/views/review/ReviewDetailPage.vue -->
<template id="view-review-detail">
  <div class="view-review-detail">
    <header class="page-header">
      <div>
        <a href="#/review" class="link-muted">← 返回审片列表</a>
        <h1 class="page-title">618 预热主文案 v3 <span class="badge badge--warning">初审中</span></h1>
        <p class="page-subtitle">李四 提交于 2 小时前 · 截止今天 18:00</p>
      </div>
      <div class="page-header__right">
        <button class="btn btn--danger">驳回</button>
        <button class="btn btn--ghost">提出修改</button>
        <button class="btn btn--primary">通过审核</button>
      </div>
    </header>

    <div class="review-layout">
      <div class="review-main">
        <div class="placeholder-panel placeholder-panel--tall">
          <img src="placeholders/tiptap-editor.png" alt="脚本只读展示占位">
          <div class="placeholder-panel__note"><b>脚本只读内容区</b> · 对应 <code>FinalReviewBody.vue</code> · 审片人能在此选中文字添加批注</div>
        </div>
      </div>
      <aside class="review-side">
        <div class="tabs">
          <div class="tab is-active">评论 <span class="badge badge--neutral">3</span></div>
          <div class="tab">变更历史</div>
          <div class="tab">相关文件</div>
        </div>
        <ul class="comment-list" id="review-comments"></ul>
        <div class="comment-compose">
          <textarea class="textarea" rows="3" placeholder="添加评论..."></textarea>
          <div class="comment-compose__foot"><label class="checkbox"><input type="checkbox">标记为解决</label><button class="btn btn--primary btn--sm">发送</button></div>
        </div>
      </aside>
    </div>
  </div>
</template>
```

- [ ] **Step 10.3: 追加 dialog-submit-review**

```html
<!-- 对应 src/views/review/SubmitReviewDialog.vue -->
<template id="dialog-submit-review">
  <div class="dialog">
    <div class="dialog__head"><h2>提交审片</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">审片阶段</span>
        <select class="input"><option>初审</option><option>复审</option><option>终审</option></select>
      </label>
      <label class="field"><span class="field__label">指派审片人</span>
        <select class="input"><option>王五(reviewer)</option><option>赵六(reviewer)</option></select>
      </label>
      <label class="field"><span class="field__label">截止时间</span><input class="input" type="datetime-local"></label>
      <label class="field"><span class="field__label">备注</span>
        <textarea class="textarea" rows="3" placeholder="给审片人的说明..."></textarea>
      </label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('已提交审片')">提交</button>
    </div>
  </div>
</template>
```

- [ ] **Step 10.4: views.css 追加样式**

```css
.view-toggle { display: flex; background: var(--c-surface-2); padding: 2px; border-radius: var(--r-md); }
.view-toggle__btn { padding: var(--s-1) var(--s-3); border-radius: var(--r-sm); font-size: 13px; color: var(--c-text-2); }
.view-toggle__btn.is-active { background: var(--c-surface); color: var(--c-text); box-shadow: 0 1px 2px rgba(0,0,0,.05); }

.kanban { display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--s-4); }
.kanban-col { background: var(--c-surface-2); border-radius: var(--r-lg); padding: var(--s-3); }
.kanban-col__head { display: flex; justify-content: space-between; align-items: center; padding: var(--s-1) var(--s-2); margin-bottom: var(--s-2); }
.kanban-col__head h3 { margin: 0; font-size: 13px; color: var(--c-text-2); }
.kanban-cards { display: flex; flex-direction: column; gap: var(--s-2); }
.kanban-card { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-md); padding: var(--s-3); cursor: pointer; transition: border-color .15s; }
.kanban-card:hover { border-color: var(--c-primary); }
.kanban-card__title { font-weight: 500; margin-bottom: var(--s-2); }
.kanban-card__meta { display: flex; justify-content: space-between; font-size: 12px; color: var(--c-text-3); margin-bottom: var(--s-2); }
.kanban-card__author { display: flex; align-items: center; gap: var(--s-1); font-size: 12px; color: var(--c-text-2); }
.avatar-xs { width: 18px; height: 18px; border-radius: 50%; background: linear-gradient(135deg, var(--c-primary), var(--c-purple)); }

.review-layout { display: grid; grid-template-columns: 1fr 380px; gap: var(--s-5); }
.review-side { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); padding: var(--s-4); display: flex; flex-direction: column; gap: var(--s-3); }

.comment-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-3); flex: 1; overflow: auto; max-height: 420px; }
.comment-item { display: grid; grid-template-columns: 32px 1fr; gap: var(--s-2); }
.comment-item .avatar-md { width: 32px; height: 32px; border-radius: 50%; background: linear-gradient(135deg, var(--c-teal), var(--c-primary)); }
.comment-item .comment-meta { display: flex; justify-content: space-between; font-size: 12px; margin-bottom: 2px; }
.comment-item .comment-meta b { color: var(--c-text); }
.comment-item .comment-meta .time { color: var(--c-text-3); }
.comment-item .comment-body { font-size: 13px; color: var(--c-text); line-height: 1.5; }
.comment-item .comment-body .timecode { display: inline-block; padding: 1px 6px; background: var(--c-primary-bg); color: var(--c-primary); border-radius: var(--r-sm); font-size: 11px; margin-right: 4px; font-family: Menlo, monospace; }
.comment-item.is-resolved { opacity: .55; }

.comment-compose { border-top: 1px solid var(--c-border-soft); padding-top: var(--s-3); }
.comment-compose__foot { display: flex; justify-content: space-between; align-items: center; margin-top: var(--s-2); }
```

- [ ] **Step 10.5: 写 review.js**

```javascript
// docs/prototype/scripts/views/review.js
function mountReviewDetail() {
  document.getElementById('review-comments').innerHTML = Mock.reviewComments.map(c => `
    <li class="comment-item ${c.resolved ? 'is-resolved' : ''}">
      <div class="avatar-md"></div>
      <div>
        <div class="comment-meta"><b>${c.author}</b><span class="time">刚刚</span></div>
        <div class="comment-body"><span class="timecode">${c.timecode}</span>${c.content}${c.resolved ? ' <span class="badge badge--success">已解决</span>' : ''}</div>
      </div>
    </li>
  `).join('')
}
function mountReviewList() {/* 静态 */}
```

- [ ] **Step 10.6: 注册路由 + 引脚本**

```html
<script src="scripts/views/review.js"></script>
```
```javascript
Router.register('/review',      { templateId: 'view-review',        nav: 'review', onMount: mountReviewList })
Router.register('/review/:id',  { templateId: 'view-review-detail', nav: 'review', onMount: mountReviewDetail })
```

- [ ] **Step 10.7: 人工验收**

- `#/review` 显示 3 列看板,每列带计数 badge
- 点一张卡片跳到 `#/review/r-1`
- 详情页左侧脚本占位图 + 右侧评论面板(3 条,含已解决)
- 点脚本编辑器页的"提交审片"按钮打开 dialog

- [ ] **Step 10.8: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型审片看板 + 详情 + 提交审片弹窗"
```

---

## Task 11: 拉片工作台占位 + 成品列表 + 创建成品弹窗

**参考源:** `src/views/breakdown/BreakdownPage.vue`, `FinalsPage.vue`, `CreateFinalsDialog.vue`

**Files:**
- Modify: `docs/prototype/index.html` (追加 3 个 template)
- Modify: `docs/prototype/styles/views.css`
- Create: `docs/prototype/scripts/views/breakdown.js`

**Steps:**

- [ ] **Step 11.1: 追加 view-breakdown 占位**

```html
<!-- 对应 src/views/breakdown/BreakdownPage.vue -->
<template id="view-breakdown">
  <div class="view-breakdown">
    <header class="page-header">
      <div>
        <a href="#/library" class="link-muted">← 返回素材库</a>
        <h1 class="page-title">拉片工作台 <span class="badge badge--info">AI 分析完成</span></h1>
        <p class="page-subtitle">新品特写 #001.mp4 · 00:24 · 对抖音爆款视频做爆点解剖</p>
      </div>
    </header>

    <div class="breakdown-layout">
      <div class="breakdown-main">
        <div class="placeholder-panel" style="aspect-ratio:16/9">
          <img src="placeholders/video-timeline.png" alt="视频 + 时间轴占位图">
          <div class="placeholder-panel__note"><b>视频播放器 + 时间轴</b> · 对应 <code>BreakdownPage.vue</code> 中的 video.js + 打点时间轴</div>
        </div>
        <div class="breakdown-tabs">
          <div class="tabs">
            <div class="tab is-active">爆点 AI 分析</div>
            <div class="tab">画面 AI 摘要</div>
            <div class="tab">口播稿</div>
          </div>
          <div class="hotspot-toolbar">
            <div class="filter-chips">
              <select class="select-sm"><option>全部类型</option><option>悬念钩子</option><option>产品卖点</option><option>CTA</option></select>
              <select class="select-sm"><option>全部等级</option><option>S 级</option><option>A 级</option><option>B 级</option></select>
            </div>
            <button class="btn btn--ghost btn--sm">+ 手动打点</button>
          </div>
          <ul class="hotspot-list" id="hotspot-list"></ul>
        </div>
      </div>
      <aside class="breakdown-side">
        <div class="rail__head"><h3>AI 任务队列</h3></div>
        <ul class="pending-queue">
          <li class="pending-item"><span class="badge badge--success">已完成</span>爆点分析 · 12s</li>
          <li class="pending-item"><span class="badge badge--success">已完成</span>画面摘要 · 8s</li>
          <li class="pending-item"><span class="badge badge--warning">进行中</span>口播稿提取 · 45%</li>
        </ul>
      </aside>
    </div>
  </div>
</template>
```

- [ ] **Step 11.2: 追加 view-finals + 占位 coming-soon**

```html
<!-- 对应 src/views/finals/FinalsPage.vue -->
<template id="view-finals">
  <div class="view-finals">
    <header class="page-header">
      <div><h1 class="page-title">成品</h1><p class="page-subtitle">已完成的视频成片</p></div>
      <div class="page-header__right">
        <button class="btn btn--primary" onclick="UI.openDialog('dialog-create-finals')">+ 新建成品</button>
      </div>
    </header>

    <div class="finals-grid" id="finals-grid"></div>
  </div>
</template>

<template id="view-coming-soon">
  <div class="view-coming-soon">
    <div class="coming-soon__wrap">
      <div class="coming-soon__icon">🚧</div>
      <h1>即将上线</h1>
      <p>此模块仍在建设中,敬请期待。</p>
    </div>
  </div>
</template>

<!-- 对应 src/views/finals/CreateFinalsDialog.vue -->
<template id="dialog-create-finals">
  <div class="dialog">
    <div class="dialog__head"><h2>新建成品</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">成品标题</span><input class="input" placeholder="例:618 预热 · 抖音横版 v1"></label>
      <label class="field"><span class="field__label">基于脚本</span>
        <select class="input"><option>618 预热主文案 v3</option><option>秋季新品口播脚本</option></select>
      </label>
      <label class="field"><span class="field__label">上传成片文件</span>
        <div class="uploader-dropzone" style="padding:var(--s-4)">拖拽文件或点击选择</div>
      </label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('成品已创建')">创建</button>
    </div>
  </div>
</template>
```

- [ ] **Step 11.3: views.css 追加样式**

```css
/* === 拉片工作台 === */
.breakdown-layout { display: grid; grid-template-columns: 1fr 320px; gap: var(--s-5); }
.breakdown-main { display: flex; flex-direction: column; gap: var(--s-4); }
.breakdown-tabs { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); padding: var(--s-4); }
.hotspot-toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: var(--s-3); }
.hotspot-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-2); }
.hotspot-item { display: grid; grid-template-columns: 64px 56px 1fr auto; gap: var(--s-3); align-items: center; padding: var(--s-3); border: 1px solid var(--c-border); border-radius: var(--r-md); }
.hotspot-item:hover { border-color: var(--c-primary); cursor: pointer; }
.hotspot-item__tc { font-family: Menlo, monospace; font-size: 13px; color: var(--c-primary); font-weight: 600; }
.breakdown-side { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); padding: var(--s-4); }
.pending-queue { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-2); }
.pending-item { display: flex; align-items: center; gap: var(--s-2); font-size: 13px; padding: var(--s-2); border-radius: var(--r-sm); background: var(--c-surface-2); }

/* === 成品网格 === */
.finals-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: var(--s-4); }
.finals-card { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); overflow: hidden; }
.finals-card__thumb { aspect-ratio: 16/9; background: var(--c-surface-2); position: relative; }
.finals-card__thumb img { width: 100%; height: 100%; object-fit: cover; }
.finals-card__dur { position: absolute; bottom: 8px; right: 8px; padding: 2px 8px; background: rgba(0,0,0,.6); color: #fff; border-radius: var(--r-sm); font-size: 12px; }
.finals-card__body { padding: var(--s-4); }
.finals-card__title { font-weight: 500; margin-bottom: var(--s-2); }
.finals-card__foot { display: flex; justify-content: space-between; align-items: center; font-size: 12px; color: var(--c-text-3); }
.platform-chips { display: flex; gap: 4px; }
.platform-chip { width: 20px; height: 20px; border-radius: var(--r-sm); display: grid; place-items: center; font-size: 10px; font-weight: 600; color: #fff; }
.platform-chip--douyin { background: #000; }
.platform-chip--xhs { background: #FF2442; }
.platform-chip--wxchannel { background: #07C160; }
.platform-chip--bili { background: #FB7299; }

/* === Coming Soon === */
.view-coming-soon { display: grid; place-items: center; min-height: calc(100vh - 140px); }
.coming-soon__wrap { text-align: center; }
.coming-soon__icon { font-size: 64px; opacity: .3; margin-bottom: var(--s-4); }
```

- [ ] **Step 11.4: 写 breakdown.js + finals 挂载**

```javascript
function mountBreakdown() {
  document.getElementById('hotspot-list').innerHTML = Mock.hotspots.map(h => `
    <li class="hotspot-item">
      <span class="hotspot-item__tc">${h.timecode}</span>
      <span class="badge badge--info">Lv.${h.level}</span>
      <div><b>${h.type}</b><div class="help-text" style="margin:2px 0 0">${h.content}</div></div>
      <button class="btn btn--ghost btn--sm">▶ 跳转</button>
    </li>
  `).join('')
}

function mountFinals() {
  const plats = { douyin: '抖', xhs: '小', wxchannel: '微', bili: 'B' }
  document.getElementById('finals-grid').innerHTML = Mock.finals.map(f => `
    <div class="finals-card">
      <div class="finals-card__thumb"><img src="https://picsum.photos/seed/${f.id}/320/180"><span class="finals-card__dur">${f.duration}</span></div>
      <div class="finals-card__body">
        <div class="finals-card__title">${f.title}</div>
        <div class="finals-card__foot">
          <div class="platform-chips">${f.platforms.map(p => `<span class="platform-chip platform-chip--${p}">${plats[p]}</span>`).join('')}</div>
          <span>${f.status === 'published' ? '已发布' : f.status === 'scheduled' ? '定时中' : '待发布'}</span>
        </div>
      </div>
    </div>
  `).join('')
}
```

- [ ] **Step 11.5: 注册路由**

```html
<script src="scripts/views/breakdown.js"></script>
```
```javascript
Router.register('/finals',            { templateId: 'view-finals',       nav: 'finals',     onMount: mountFinals })
Router.register('/breakdown/:assetId',{ templateId: 'view-breakdown',    nav: 'library',    onMount: mountBreakdown })
Router.register('/publish',           { templateId: 'view-coming-soon',  nav: 'publish' })
Router.register('/analytics',         { templateId: 'view-coming-soon',  nav: 'analytics' })
```

- [ ] **Step 11.6: 人工验收**

- `#/breakdown/a-1` 显示视频占位 + 爆点列表(3 条) + 右侧 AI 队列
- `#/finals` 显示 3 张成品卡片,平台角标正确(抖/小/微/B)
- `#/publish`, `#/analytics` 显示"即将上线"
- 点"+ 新建成品"弹 dialog

- [ ] **Step 11.7: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型拉片占位 + 成品列表 + 分发/数据 coming soon"
```

---

## Task 12: 团队 + 设置 5 个面板 + 通知抽屉 + 创建工作区弹窗

**参考源:** `src/views/team/TeamPage.vue`, `src/views/settings/*`, `src/components/NotificationPanel.vue`, `src/components/workspace/CreateWorkspaceDialog.vue`

**Files:**
- Modify: `docs/prototype/index.html` (追加 ~9 个 template)
- Modify: `docs/prototype/styles/views.css`
- Create: `docs/prototype/scripts/views/team.js`
- Create: `docs/prototype/scripts/views/settings.js`

**Steps:**

- [ ] **Step 12.1: 追加 view-team + 邀请弹窗**

```html
<template id="view-team">
  <div class="view-team">
    <header class="page-header">
      <div><h1 class="page-title">团队</h1><p class="page-subtitle">管理当前工作区成员</p></div>
      <div class="page-header__right">
        <button class="btn btn--primary" onclick="UI.openDialog('dialog-invite-member')">+ 邀请成员</button>
      </div>
    </header>
    <table class="data-table">
      <thead><tr><th>成员</th><th>邮箱</th><th>角色</th><th>加入时间</th><th></th></tr></thead>
      <tbody id="team-body"></tbody>
    </table>
  </div>
</template>

<template id="dialog-invite-member">
  <div class="dialog">
    <div class="dialog__head"><h2>邀请成员</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">邮箱(每行一个)</span>
        <textarea class="textarea" rows="4" placeholder="alice@company.com&#10;bob@company.com"></textarea>
      </label>
      <label class="field"><span class="field__label">角色</span>
        <select class="input"><option>editor 剪辑师</option><option>reviewer 审片人</option><option>org_admin 管理员</option></select>
      </label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('邀请已发送')">发送邀请</button>
    </div>
  </div>
</template>
```

- [ ] **Step 12.2: 追加 settings 外壳 + 5 个面板**

```html
<!-- 对应 src/views/settings/SettingsLayout.vue -->
<template id="view-settings">
  <div class="view-settings">
    <aside class="settings-nav">
      <h3>设置</h3>
      <a href="#/settings/workspace"   data-setnav="workspace">工作区</a>
      <a href="#/settings/storage"     data-setnav="storage">对象存储</a>
      <a href="#/settings/ai-model"    data-setnav="ai-model">AI 模型</a>
      <a href="#/settings/permissions" data-setnav="permissions">权限</a>
      <a href="#/settings/extension"   data-setnav="extension">浏览器插件</a>
    </aside>
    <main class="settings-main" id="settings-outlet"></main>
  </div>
</template>

<template id="panel-workspace">
  <section>
    <h2>工作区设置</h2>
    <div class="form-card">
      <label class="field"><span class="field__label">工作区名称</span><input class="input" value="默认工作区"></label>
      <label class="field"><span class="field__label">简介</span><textarea class="textarea" rows="3">短视频团队的共享空间</textarea></label>
      <label class="field"><span class="field__label">Logo</span><div class="uploader-dropzone" style="padding:var(--s-4)">上传 Logo</div></label>
    </div>
    <div class="form-card form-card--danger">
      <h3>危险操作</h3>
      <p class="help-text">删除工作区后不可恢复,所有素材 / 脚本 / 成品都会被清除。</p>
      <button class="btn btn--danger">删除工作区</button>
    </div>
  </section>
</template>

<template id="panel-storage">
  <section>
    <h2>对象存储</h2>
    <div class="form-card">
      <div class="radio-group">
        <label class="radio-card"><input type="radio" name="storage" checked><b>MinIO</b><span>本地开发</span></label>
        <label class="radio-card"><input type="radio" name="storage"><b>腾讯云 COS</b><span>生产推荐</span></label>
        <label class="radio-card"><input type="radio" name="storage"><b>阿里云 OSS</b></label>
      </div>
      <label class="field"><span class="field__label">Endpoint</span><input class="input" value="http://localhost:9000"></label>
      <label class="field"><span class="field__label">Access Key</span><input class="input" placeholder="••••••"></label>
      <label class="field"><span class="field__label">Secret Key</span><input class="input" type="password" placeholder="••••••"></label>
      <label class="field"><span class="field__label">Bucket</span><input class="input" value="reels-studio-dev"></label>
      <div style="display:flex;gap:var(--s-2)"><button class="btn btn--ghost">测试连接</button><button class="btn btn--primary">保存</button></div>
    </div>
  </section>
</template>

<template id="panel-ai-model">
  <section>
    <h2>AI 模型</h2>
    <div class="form-card">
      <h3>通义千问 VL(唯一启用)</h3>
      <label class="field"><span class="field__label">API Key</span><input class="input" type="password" value="sk-••••••••••••"></label>
      <label class="field"><span class="field__label">模型版本</span>
        <select class="input"><option>qwen-vl-max</option><option>qwen-vl-plus</option></select>
      </label>
      <label class="checkbox"><input type="checkbox" checked> 启用</label>
    </div>
    <div class="form-card form-card--muted">
      <h3>本地 Whisper(已禁用)</h3>
      <p class="help-text">保留代码,但不启用。若启用需自备 GPU 服务。</p>
      <label class="checkbox"><input type="checkbox"> 启用</label>
    </div>
  </section>
</template>

<template id="panel-permissions">
  <section>
    <h2>角色与权限</h2>
    <table class="data-table permission-table">
      <thead><tr><th>能力</th><th>管理员</th><th>剪辑师</th><th>审片人</th></tr></thead>
      <tbody>
        <tr><td>素材上传 / 删除</td><td>✓</td><td>✓</td><td>—</td></tr>
        <tr><td>AI 解析调用</td><td>✓</td><td>✓</td><td>—</td></tr>
        <tr><td>脚本创建 / 编辑</td><td>✓</td><td>✓</td><td>—</td></tr>
        <tr><td>脚本审核</td><td>✓</td><td>—</td><td>✓</td></tr>
        <tr><td>成品发布</td><td>✓</td><td>✓</td><td>—</td></tr>
        <tr><td>工作区设置</td><td>✓</td><td>—</td><td>—</td></tr>
        <tr><td>成员邀请 / 移除</td><td>✓</td><td>—</td><td>—</td></tr>
      </tbody>
    </table>
  </section>
</template>

<template id="panel-extension">
  <section>
    <h2>浏览器插件</h2>
    <div class="form-card">
      <div style="display:flex;gap:var(--s-4);align-items:center">
        <div style="width:64px;height:64px;background:var(--c-primary-bg);border-radius:var(--r-lg);display:grid;place-items:center;font-size:28px">⚓</div>
        <div><h3 style="margin:0">Reels Studio 素材助手</h3><p class="help-text" style="margin:2px 0 0">Chrome / Edge 浏览器扩展,一键保存网页视频到素材库</p></div>
        <a class="btn btn--primary" href="#" style="margin-left:auto">下载安装包</a>
      </div>
    </div>
    <div class="form-card">
      <h3>认证 Token</h3>
      <p class="help-text">插件需要此 Token 才能把素材送入你的工作区</p>
      <div style="display:flex;gap:var(--s-2)"><input class="input" readonly value="rsk_ws-1_••••••••••••••••"><button class="btn btn--ghost">复制</button><button class="btn btn--ghost">重置</button></div>
    </div>
  </section>
</template>
```

- [ ] **Step 12.3: 追加通知抽屉 + 创建工作区弹窗**

```html
<template id="drawer-notifications">
  <aside class="drawer">
    <div class="drawer__head"><h2>通知</h2><button class="dialog__close" onclick="UI.closeAllDrawers()">×</button></div>
    <div class="drawer__body">
      <div class="notif-tabs">
        <div class="tab is-active">全部</div>
        <div class="tab">未读 2</div>
        <div class="tab">@ 我</div>
      </div>
      <ul class="notif-list" id="notif-list"></ul>
    </div>
  </aside>
</template>

<!-- 对应 src/components/workspace/CreateWorkspaceDialog.vue -->
<template id="dialog-create-workspace">
  <div class="dialog">
    <div class="dialog__head"><h2>创建工作空间</h2><button class="dialog__close" onclick="UI.closeAllDialogs()">×</button></div>
    <div class="dialog__body">
      <label class="field"><span class="field__label">工作区名称</span><input class="input" placeholder="例:新锐短视频团队"></label>
      <label class="field"><span class="field__label">简介(可选)</span><textarea class="textarea" rows="3"></textarea></label>
    </div>
    <div class="dialog__foot">
      <button class="btn btn--ghost" onclick="UI.closeAllDialogs()">取消</button>
      <button class="btn btn--primary" onclick="UI.closeAllDialogs(); UI.toast('工作区已创建')">创建</button>
    </div>
  </div>
</template>
```

- [ ] **Step 12.4: views.css 追加样式**

```css
/* === 设置 === */
.view-settings { display: grid; grid-template-columns: 200px 1fr; gap: var(--s-6); margin: calc(var(--s-6) * -1); padding: var(--s-6); min-height: calc(100vh - 56px); }
.settings-nav { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); padding: var(--s-3); height: fit-content; position: sticky; top: var(--s-6); }
.settings-nav h3 { margin: 0 0 var(--s-2); padding: var(--s-2); font-size: 13px; color: var(--c-text-2); }
.settings-nav a { display: block; padding: var(--s-2) var(--s-3); border-radius: var(--r-md); font-size: 13px; color: var(--c-text); }
.settings-nav a:hover { background: var(--c-surface-2); }
.settings-nav a.is-active { background: var(--c-primary-bg); color: var(--c-primary); font-weight: 500; }
.settings-main { max-width: 720px; }
.settings-main section h2 { margin: 0 0 var(--s-4); font-size: 18px; }
.settings-main section h3 { margin: 0 0 var(--s-2); font-size: 14px; }

.form-card { background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-lg); padding: var(--s-5); margin-bottom: var(--s-4); display: flex; flex-direction: column; gap: var(--s-3); }
.form-card--danger { border-color: #FFCDD2; background: rgba(217, 59, 48, .03); }
.form-card--muted { opacity: .7; }

.radio-group { display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--s-2); }
.radio-card { display: flex; flex-direction: column; gap: 2px; padding: var(--s-3); border: 1px solid var(--c-border); border-radius: var(--r-md); cursor: pointer; }
.radio-card:has(input:checked) { border-color: var(--c-primary); background: var(--c-primary-bg); }
.radio-card input { position: absolute; opacity: 0; }
.radio-card b { font-size: 13px; }
.radio-card span { font-size: 11px; color: var(--c-text-3); }

.permission-table td:not(:first-child) { text-align: center; color: var(--c-success); font-weight: 600; }

/* === 通知面板 === */
.notif-tabs { display: flex; gap: var(--s-3); border-bottom: 1px solid var(--c-border-soft); margin-bottom: var(--s-3); }
.notif-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--s-1); }
.notif-item { padding: var(--s-3); border-radius: var(--r-md); cursor: pointer; display: flex; gap: var(--s-2); font-size: 13px; }
.notif-item:hover { background: var(--c-surface-2); }
.notif-item.is-unread::before { content:''; width: 8px; height: 8px; border-radius: 50%; background: var(--c-primary); margin-top: 6px; flex-shrink: 0; }
.notif-item__meta { color: var(--c-text-3); font-size: 11px; margin-top: 2px; }
```

- [ ] **Step 12.5: 写 team.js / settings.js + 通知抽屉逻辑**

```javascript
// docs/prototype/scripts/views/team.js
function mountTeam() {
  const roleLabels = { org_admin: '管理员', editor: '剪辑师', reviewer: '审片人' }
  document.getElementById('team-body').innerHTML = Mock.teamMembers.map(m => `
    <tr>
      <td><div style="display:flex;align-items:center;gap:var(--s-2)"><div class="avatar-xs"></div>${m.name}</div></td>
      <td>${m.email}</td>
      <td><span class="badge badge--neutral">${roleLabels[m.role]}</span></td>
      <td>${m.joinedAt}</td>
      <td><button class="btn btn--ghost btn--sm">⋯</button></td>
    </tr>
  `).join('')
}
```

```javascript
// docs/prototype/scripts/views/settings.js
function mountSettings(activePanel) {
  const outlet = document.getElementById('settings-outlet')
  const panelTpl = document.getElementById('panel-' + activePanel)
  if (panelTpl) {
    outlet.innerHTML = ''
    outlet.appendChild(panelTpl.content.cloneNode(true))
  }
  document.querySelectorAll('.settings-nav a').forEach(a => {
    a.classList.toggle('is-active', a.dataset.setnav === activePanel)
  })
}

function mountSettingsWorkspace()   { mountSettings('workspace')   }
function mountSettingsStorage()     { mountSettings('storage')     }
function mountSettingsAIModel()     { mountSettings('ai-model')    }
function mountSettingsPermissions() { mountSettings('permissions') }
function mountSettingsExtension()   { mountSettings('extension')   }

function openNotifDrawer() {
  UI.openDrawer('drawer-notifications')
  setTimeout(() => {
    document.getElementById('notif-list').innerHTML = Mock.notifications.map(n => `
      <li class="notif-item ${n.unread ? 'is-unread' : ''}">
        <div><div>${n.title}</div><div class="notif-item__meta">${n.time}</div></div>
      </li>
    `).join('')
  }, 50)
}
```

- [ ] **Step 12.6: 给 AppShell 里的通知按钮绑定事件**

在 `router.js` 的 `render()` 注入 shell 后,追加:

```javascript
const notifBtn = document.getElementById('notif-btn')
if (notifBtn) notifBtn.onclick = openNotifDrawer
```

- [ ] **Step 12.7: 注册路由**

```html
<script src="scripts/views/team.js"></script>
<script src="scripts/views/settings.js"></script>
```

```javascript
Router.register('/team',                 { templateId: 'view-team',     nav: 'team',     onMount: mountTeam })
Router.register('/settings/workspace',   { templateId: 'view-settings', nav: 'settings', onMount: mountSettingsWorkspace })
Router.register('/settings/storage',     { templateId: 'view-settings', nav: 'settings', onMount: mountSettingsStorage })
Router.register('/settings/ai-model',    { templateId: 'view-settings', nav: 'settings', onMount: mountSettingsAIModel })
Router.register('/settings/permissions', { templateId: 'view-settings', nav: 'settings', onMount: mountSettingsPermissions })
Router.register('/settings/extension',   { templateId: 'view-settings', nav: 'settings', onMount: mountSettingsExtension })
```

- [ ] **Step 12.8: 人工验收**

- `#/team` 显示 3 行成员表格
- `#/settings/workspace` 显示工作区表单,左侧 nav 高亮
- 5 个 settings 面板逐个点,都能正常切换且 nav 高亮
- 顶部 🔔 按钮点击打开通知抽屉,显示 3 条通知,2 条未读有蓝点
- 点工作区切换 → 弹 popover 含 "创建新工作区"

- [ ] **Step 12.9: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型团队 + 设置 5 面板 + 通知抽屉 + 创建工作区弹窗"
```

---

## Task 13: 角色切换器 + 数据状态切换器(右下角悬浮控制面板)

**目标:** 让 AI 在网页端能一键切换"不同角色视角"和"空/少/满数据状态",看到同一页面的多种形态。

**Files:**
- Create: `docs/prototype/scripts/state-switcher.js`
- Modify: `docs/prototype/index.html` (追加浮层 HTML + 脚本引用)
- Modify: `docs/prototype/styles/components.css`

**Steps:**

- [ ] **Step 13.1: index.html 追加浮层(放在 body 末尾)**

```html
<div class="state-switcher" id="state-switcher">
  <button class="state-switcher__toggle" onclick="toggleStateSwitcher()">⚙ 原型控制</button>
  <div class="state-switcher__panel" id="state-panel" hidden>
    <h4>角色</h4>
    <div class="state-options">
      <label class="pill-radio"><input type="radio" name="role" value="org_admin" checked>管理员</label>
      <label class="pill-radio"><input type="radio" name="role" value="editor">剪辑师</label>
      <label class="pill-radio"><input type="radio" name="role" value="reviewer">审片人</label>
    </div>
    <h4>数据状态</h4>
    <div class="state-options">
      <label class="pill-radio"><input type="radio" name="dataState" value="empty">空</label>
      <label class="pill-radio"><input type="radio" name="dataState" value="few">少</label>
      <label class="pill-radio"><input type="radio" name="dataState" value="full" checked>满</label>
    </div>
    <h4>当前路由</h4>
    <div class="state-route"><code id="state-route-text">/dashboard</code></div>
  </div>
</div>

<script src="scripts/state-switcher.js"></script>
```

- [ ] **Step 13.2: 写 state-switcher.js**

```javascript
// docs/prototype/scripts/state-switcher.js
const State = { role: 'org_admin', dataState: 'full' }

function toggleStateSwitcher() {
  const p = document.getElementById('state-panel')
  p.hidden = !p.hidden
}

document.addEventListener('change', e => {
  if (e.target.name === 'role') {
    State.role = e.target.value
    applyRoleGate()
  }
  if (e.target.name === 'dataState') {
    State.dataState = e.target.value
    applyDataState()
  }
})

function applyRoleGate() {
  // admin 才能看到团队/设置
  document.querySelectorAll('[data-role-gate="org_admin"]').forEach(el => {
    el.style.display = State.role === 'org_admin' ? '' : 'none'
  })
  // editor 看到的"提交审片"按钮、reviewer 看到的"通过/驳回"按钮,由各自视图自行判断
  document.body.dataset.role = State.role
}

function applyDataState() {
  // 数据状态由各视图在 onMount 时读 State.dataState 来决定显示多少条
  // 此处只触发当前视图重新渲染
  if (location.hash) {
    const event = new Event('hashchange')
    window.dispatchEvent(event)
  }
}

// 路由变化时更新浮层路由显示
window.addEventListener('hashchange', () => {
  const el = document.getElementById('state-route-text')
  if (el) el.textContent = location.hash.slice(1) || '/dashboard'
})
```

- [ ] **Step 13.3: 修改 library.js 让它读 State.dataState**

在 `render()` 开头加:

```javascript
const stateFactor = State.dataState === 'empty' ? 0 : State.dataState === 'few' ? 4 : Mock.assets.length
const list = Mock.assets.slice(0, stateFactor).filter(a => ...)
```

(对 scripts / reviews / finals 同样处理,这里只举例素材库)

- [ ] **Step 13.4: components.css 追加浮层样式**

```css
.state-switcher { position: fixed; bottom: 20px; right: 20px; z-index: 150; }
.state-switcher__toggle { background: var(--c-text); color: #fff; padding: var(--s-2) var(--s-3); border-radius: var(--r-md); box-shadow: 0 8px 20px rgba(0,0,0,.15); font-size: 12px; }
.state-switcher__panel { position: absolute; bottom: 44px; right: 0; width: 240px; background: var(--c-surface); border: 1px solid var(--c-border); border-radius: var(--r-md); box-shadow: 0 12px 32px rgba(0,0,0,.12); padding: var(--s-3); }
.state-switcher__panel h4 { margin: 0 0 var(--s-1); font-size: 11px; color: var(--c-text-3); text-transform: uppercase; letter-spacing: .5px; }
.state-switcher__panel h4:not(:first-child) { margin-top: var(--s-3); }
.state-options { display: flex; gap: var(--s-1); flex-wrap: wrap; }
.state-options .pill-radio { padding: 4px 10px; font-size: 12px; }
.state-route code { display: block; padding: var(--s-1) var(--s-2); background: var(--c-surface-2); border-radius: var(--r-sm); font-size: 11px; font-family: Menlo, Consolas, monospace; }
```

- [ ] **Step 13.5: 人工验收**

- 右下角"⚙ 原型控制"按钮可见
- 点展开后显示 3 个 role + 3 个 dataState
- 切换 role 为 reviewer,侧边栏"团队/设置"消失
- 切换 dataState 为 empty,素材库显示空状态
- 切换为 few,素材库显示 4 张卡片

- [ ] **Step 13.6: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型右下角状态切换器(角色/数据量)"
```

---

## Task 14: README + 组件出处注释 + AI 换肤指南

**目标:** 让网页端 AI 拿到这份原型时**立刻知道该怎么改**,并且**不改不该改的地方**。

**Files:**
- Create: `docs/prototype/README.md`

**Steps:**

- [ ] **Step 14.1: 写 README.md**

```markdown
# Reels Studio 可点击 HTML 原型

## 这是什么

一份纯静态 HTML + CSS + JS 的 Reels Studio 完整视觉原型,覆盖 18 个页面和 15+ 个弹窗。双击 `index.html` 即可打开,无需服务器。

## 给 AI 的换肤指南(**请认真读**)

### 你的任务

把当前的**苹果 HIG 灰白蓝**风格改造成**金色风格**。风格方向你可以自由发挥(香槟金 / 玫瑰金 / 暗夜金 / 奢华黑金 等任选),但必须:

1. 保持"信息优先,克制奢华"的基调(这是一个生产力工具,不是奢侈品站)
2. 保持 WCAG AA 对比度(正文对背景至少 4.5:1)
3. 保留交互反馈(hover / focus / active 状态要清晰)

### 你**只能改**以下文件

- `styles/tokens.css` — **主战场**,改这里的 CSS 变量即可让全站换肤
- `styles/components.css` — 可微调组件细节(圆角、阴影、间距)
- `styles/views.css` — 可微调布局/间距,但不要重写结构

### 你**不可以改**

- 任何 `.html` 文件的 HTML 结构(会破坏信息架构,落地时我要 diff)
- 任何 `.js` 文件(那是交互逻辑)
- `styles/base.css` 里的 reset(保持浏览器兼容)

### 推荐的改造路径

1. 改 `tokens.css` 里的:
   - `--c-primary` 及其 hover / bg 变体(主色从蓝 → 金)
   - `--c-bg`, `--c-surface`, `--c-surface-2`(背景从冷灰 → 暖底)
   - `--c-text`, `--c-text-2`, `--c-text-3`(如果换成深色模式)
   - `--c-border`, `--c-border-2`, `--c-border-soft`
   - `--r-*`(圆角,可以更圆润或更锐利)
   - `--s-*`(间距,一般不需要改)
2. 在 `tokens.css` 末尾追加 `--shadow-*` 变量定义阴影风格(原项目没有阴影 token,是你的发挥空间)
3. 若需要,在 `components.css` 里微调 `.btn`、`.card`、`.dialog` 的具体效果

### 给我一份 changelog

改完后在 `tokens.css` 顶部加一个注释块:

```css
/* ============================================================
 * 金色风格改造 · 改动说明(2026-04-17 完成)
 * 主色:原 #0071E3 → 新 #D4AF37(香槟金)
 * 背景:原 #F5F5F7 → 新 #FAF8F3(象牙白)
 * 深色装饰:新增 --c-ink #1A1611(沉香黑,顶栏/登录页)
 * 主要阴影:新增 --sh-primary-glow 金色辉光 / --sh-logo-glow logo 金辉
 * 金属渐变:新增 --grad-gold-metal / --grad-gold-shine / --grad-hero-gold
 * 风格关键词:香槟金 + 古铜金 + 沉香黑 + 象牙白
 * ============================================================ */
```

---

## 给人的使用说明

- 双击 `index.html`(或用任意静态服务如 `npx serve docs/prototype/`)
- 入口账号:任意(点登录直接放行)
- 右下角"⚙ 原型控制"可切换角色/数据状态
- URL hash 即路由,可以直接改 hash 跳到任何页面

## 覆盖范围

18 个路由 / 15+ 弹窗 / 2 个抽屉,详见 `app.js` 路由表。

## 组件-源文件对照

每个 `<template>` 顶部的注释标注了对应的 Vue 源文件(`reels-studio-web/src/views/...`),方便样式改动最终落地到真实项目时快速定位。

## 限制

以下复杂组件用 PNG 占位图 + 说明浮层替代,不做真交互:
- TipTap 分镜脚本编辑器
- video.js 视频播放器 + 时间轴
- Konva 爆点选区画布

这是刻意选择:原型关注信息架构和样式,这些复杂组件的交互不影响换肤决策。
```

- [ ] **Step 14.2: 全量点测一遍,记录发现的问题**

按以下顺序走一遍,修掉明显 bug:

1. `/login` → 登录 → `/workspace-select` → 选卡片 → `/dashboard`
2. `/library` → 点素材 → 抽屉 → 关闭 → 切换筛选 → 批量选 → 开 AI 解析 dialog
3. `/script` → 点行 → `/script/editor/s-1` → 提交审片 dialog
4. `/review` → 点卡片 → `/review/r-1` → 评论
5. `/breakdown/a-1` → 查看爆点
6. `/finals` → 新建成品 dialog
7. `/team` → 邀请
8. `/settings/workspace` → 切到其他 4 个面板
9. 切换角色为 reviewer → 侧边栏团队/设置消失
10. 切换数据状态为 empty → 素材库显示空态

- [ ] **Step 14.3: 提交**

```bash
git add docs/prototype/
git commit -m "全栈: 原型 README + AI 换肤指南 + 全量点测修复"
```

---

## Task 15: 最终打磨 + 真截图替换占位

**目标:** 让原型观感更接近真项目(真截图 + 微调动效 + 视觉一致性)。

**Files:**
- 替换: `docs/prototype/placeholders/tiptap-editor.png` (用 gstack /browse 打开真项目编辑器截图)
- 替换: `docs/prototype/placeholders/video-timeline.png`
- 微调: 所有 CSS

**Steps:**

- [ ] **Step 15.1: 如果前端能起,用 gstack /browse 截图**

```bash
# 启动前端(如果环境允许)
pnpm --dir reels-studio-web dev
# 用 /browse 打开编辑器页面 → 截图保存为 docs/prototype/placeholders/tiptap-editor.png
```

如果前端起不来,就用截图工具手动从现有项目截,或继续用 placeholder.com 的占位。

- [ ] **Step 15.2: 检查所有视图在 1440px 宽度下无横向滚动**

用 F12 设 viewport 为 1440 × 900,逐路由检查。

- [ ] **Step 15.3: 检查对比度(简易目测)**

所有 `badge`, `button`, 正文 文字 对背景肉眼可见无吃力感。

- [ ] **Step 15.4: 提交**

```bash
git add docs/prototype/
git commit -m "fe: 原型最终打磨 + 真截图替换"
```

---

## 自查清单

在移交前对照这份清单逐条确认:

**Spec 覆盖:**
- [ ] 18 个路由全部实现(login / workspace-select / dashboard / library / library/manage 省略 — 标注 M2 后续 / script / script/editor/:id / script/view/:id / review / review/:id / finals / breakdown/:assetId / publish / analytics / team / settings × 5)

> 说明:`library/manage`(库管理)在 M1 阶段优先级较低,本原型未单独出页面,如有需要可作为 Task 16 单独补。

- [ ] 15 个弹窗: URL 导入 / 批量上传 / AI 解析 / 批量打标 / 关联脚本 / 新建脚本 / AI 生成脚本 / 提交审片 / 邀请成员 / 新建成品 / 创建工作区 / (通知抽屉 / 素材详情抽屉 都已实现)

> 说明:`ContextDrawer` 已内嵌在脚本编辑器布局中,不单独做抽屉;`SelectionPopover` 由 `UI.togglePopover()` 通用实现。

**AI 换肤友好度:**
- [ ] tokens.css 从项目原版复制,所有变量名一致
- [ ] README.md 明确告诉 AI"只改 tokens,不改 HTML/JS"
- [ ] 每个 template 顶部有源 Vue 文件注释

**交互完整度:**
- [ ] 侧边栏 7 项 + 2 项 admin 项,点击均跳转正确路由并高亮
- [ ] 角色切换器可影响 admin-only 路由的可见性
- [ ] 数据状态切换器可影响列表的条数
- [ ] 所有弹窗能打开 / 关闭(点遮罩、点 ×、ESC)
- [ ] 抽屉能打开 / 关闭

**视觉一致性:**
- [ ] 所有颜色都走 CSS 变量,无 `#xxx` 裸值
- [ ] 所有间距都走 `--s-*` 变量
- [ ] 所有圆角都走 `--r-*` 变量

---

## Execution Handoff

**Plan complete and saved to `collab/plans/2026-04-17-reels-html-prototype.md`. Two execution options:**

**1. Subagent-Driven(推荐)** — 我每个 Task 派发一个全新的 subagent 执行,中间 review,快速迭代;适合这种任务边界清晰的工作

**2. Inline Execution** — 在当前会话中按任务顺序执行,带 checkpoint 供你 review

**Which approach?**
