# Reels Studio · 开发计划 v2

> 2026-04-12 重制。基于代码盘点的真实状态制定。
> 单人全栈开发，扁平沟通，聚焦核心体验。

---

## 已有基础（盘点结论）

后端 15 个模块全部 **FUNCTIONAL**，17 个 Flyway 迁移，核心端点齐全：
- 分片上传 + 合并 + 入库 ✅
- URL 导入（占位 asset + P0 入队）✅
- AI 解析管线 P0/P1/P2 ✅（QianwenVlEngine 真实 API 调用）
- AI 任务 Worker（Redis Stream，feature-gated，默认关闭）✅
- 登录/工作区/素材库/文件夹/脚本/审片/成品/团队/通知/仪表盘 ✅

前端 22 个页面，核心页面 API 已对接：
- 素材库页（网格/瀑布流/列表 + 文件夹树 + 筛选）✅
- 批量上传对话框（3 并发 worker，进度条已写）✅
- 拖拽上传区（进度条已写）✅
- AI 任务面板（5s 轮询，状态徽章，点击跳转）✅
- 素材详情面板（video.js 播放 + 4 tab + AI 解析触发）✅
- 浏览器插件（`reels-studio-extension/`，抖音 MVP 已存在）✅

**核心问题**：功能存在但体验不达标。上传进度"看不到"是 bug 不是缺失；AI 解析结果展示不够突出；插件只支持抖音且无进度回传。

---

## 总体方向

1. **修 bug，补体验** — 已有功能打磨到可用
2. **AI 解析是核心** — 解析触发/进度/结果展示要做到极致
3. **插件增强** — 通用视频检测 + 双端进度
4. **苹果级 UI** — 严格 HIG，逐页打磨
5. **AI 只走千问 VL API** — 本地 Whisper 代码保留不执行

---

## P1 · Bug 修复 + 上传体验

> 让已有功能真正可用

| # | 任务 | 现状 | 目标 |
|---|------|------|------|
| 1.1 | 拖拽上传进度可见 | 代码有进度逻辑但实际看不到 | 定位 bug，修复进度条渲染，实时显示百分比和速度 |
| 1.2 | 上传完成后列表刷新 | 需验证 | 上传完自动刷新素材列表，新素材高亮显示 |
| 1.3 | 逐页 bug 扫描 | 用户反馈有 bug | 登录→素材库→上传→详情→AI 解析，走一遍核心流程，记录并修复 |

**验收**：拖拽上传视频全程进度可见，完成后列表刷新，核心流程无阻断性 bug

---

## P2 · AI 解析全流程体验

> 产品核心差异化，需要重点打磨

| # | 任务 | 现状 | 目标 |
|---|------|------|------|
| 2.1 | 启用 AI Worker + 只走千问 VL | Worker 默认关闭，P1 走本地 Whisper | 开启 Worker，P1 禁用（或跳过），P2 千问 VL 作为唯一 AI 解析路径 |
| 2.2 | 解析进度实时反馈 | AiTaskPanel 5s 轮询，信息不够丰富 | 解析状态显眼提示，进度百分比，预估剩余时间，解析中的动画效果 |
| 2.3 | 解析任务管理 | 有列表但功能单一 | 未完成任务**可删除/取消**，失败任务可重试，批量操作 |
| 2.4 | 解析结果精心设计 | DetailPanel 有 AI tab 但展示简陋 | 结构化卡片展示：视频摘要、智能标签、场景分析、情绪判断、人物检测，布局层次分明 |

**验收**：触发解析 → 实时进度清晰可见 → 未完成可删除 → 结果页信息丰富、设计精美

---

## P3 · 浏览器插件增强

> 从抖音 MVP 扩展为通用视频检测 + 双端进度

| # | 任务 | 现状 | 目标 |
|---|------|------|------|
| 3.1 | 通用视频 URL 检测 | 只支持抖音 meta/jsonld/DOM | 检测任意页面 `<video>` 元素 src + 网络请求中的视频 URL，视频上悬浮标志 |
| 3.2 | 插件 Popup 重新设计 | 基础 popup | 点击悬浮标志唤起，显示检测到的 URL 列表，一键保存到平台，金色主题 UI |
| 3.3 | 服务端视频拉取 + 双端进度 | URL 导入只创建占位 asset | 服务端实际下载视频，进度通过 SSE/WebSocket 推送，**网页端 + 插件端同时显示** |

**验收**：任意视频网站 → 视频上出现悬浮标志 → 点击保存 → 双端实时进度 → 拉取完成自动入库

---

## P4 · UI 品质打磨

> 金色主题设计系统标准，逐页提升

| # | 任务 | 目标 |
|---|------|------|
| 4.1 | 素材库页重新设计 | 核心页面，三种视图（网格/瀑布流/列表）全部精致化 |
| 4.2 | AI 解析相关页面 | 解析进度、结果展示、任务列表按金色主题精心设计 |
| 4.3 | 全局风格统一 | 登录、仪表盘、设置、脚本、审片等页面对齐金色主题设计语言 |

**验收**：每个页面视觉质量达到顶级内部工具水准，通过 design-system 规范检查

---

## P5 · 剩余功能完善

> 按需推进

| # | 任务 |
|---|------|
| 5.1 | 脚本编辑器完善（TipTap） |
| 5.2 | 审片流程打磨 |
| 5.3 | 成品管理 + 导出 |
| 5.4 | 多平台分发（抖音/B站 OAuth） |
| 5.5 | 数据看板（ECharts） |

---

## 当前状态

| 计划 | 状态 | 备注 |
|------|------|------|
| **P1 Bug 修复 + 上传体验** | ✅ 完成 | 1.1 上传进度 ✅ · 1.3 bug 扫描 ✅ · AI 设置页已删 |
| **P2 AI 解析全流程体验** | ✅ 完成 | 2.1 Worker ✅ · 2.2 进度 ✅ · 2.3 结果+删除 ✅ · 2.4 批量 ✅ · M2 多引擎 ✅ |
| **P3 浏览器插件增强** | ✅ 完成 | 3.1 通用检测 ✅ · 3.2 Popup 重设计 ✅ · 3.3 服务端拉取 ✅ · 3.7 社交指标 ✅ |
| **素材库 文件夹管理 / 拖拽** | ✅ 完成 | 追加需求,不在原 P1~P5 结构里 |
| **P4 UI 品质打磨** | ✅ 完成 | 逐页按金色主题精致化已落地 · 2026-04-17 由苹果蓝整体迁移至金色 |
| P5 剩余功能完善 | 🟡 进行中 | 5.1 TipTap AI 脚本生成 WIP（uncommitted） |

**已完成**（2026-04-12）：
- P1.1 上传进度 bug 修复 + 全局拖拽上传（d55e490）
- P2 AI 解析结果展示：视频摘要 + 标签 + 场景/情绪/类型四宫格（057d5fb）
- P2 解析任务删除：pending/failed 可删，DELETE 端点（057d5fb）
- P2.1 启用 AI Worker：application.yml 开启 worker + stream-publish（72ad489）
- P2.2 解析进度实时显示：V18 迁移 + 管线各阶段进度更新 + 前端进度条（72ad489）
- 前端 AI 触发简化为只有"AI 解析"按钮（P2 千问 VL）
- P2.4 批量 AI 解析：BatchActionBar"AI 解析"按钮 + 自动打开队列面板（4ff8726）
- P1.3 逐页 bug 扫描：无阻断性 bug，删除 AI 模型设置页（c055716）
- P3 浏览器插件重构：通用检测 + 悬浮 badge + Popup 列表 + 服务端拉取（2759bad, 031c96c）

**已完成**（2026-04-13）：
- 素材库文件夹管理补齐（a128e79）：
  - 新建 / 重命名 / 删除文件夹入口（左侧树 + 节点 hover `…` 菜单 + 右键）
  - FolderTree 默认全部展开（按 nodes 重建 `expanded` Set）
  - 素材卡片 `draggable=true` + dragstart 写 `application/x-reels-asset-ids`
  - 拖拽素材 → 文件夹节点 / 全部素材根：新增 `POST /api/v1/folders/move-assets`
  - 拖拽文件夹 → 另一个文件夹 / 根：复用 `PUT /api/v1/folders/{id}` 的 parentId(path 重算)
  - 非空删除拦截：前端预判 + 后端 `FOLDER_NOT_EMPTY 400024` 兜底
  - 批量 AI 解析确认弹窗:已解析/解析中跳过,pending 才入队,避免重复触发
- P2 · M2 视觉引擎多模型策略(50ee4ec):
  - V23 `ai_parse_task` 新增 `engine` 列
  - 新类 `VisionEngineRegistry` + `OpenAiCompatibleVisionClient` + `VisionEngineDescriptor`
  - 删除 `QianwenVlEngine` / `StubVisionEngine` / `VisionAnalysisEngine` 接口(已统一)
  - 全部视觉模型走云雾(yunwu.ai)中转,OpenAI 兼容协议,一把 yunwu key 跑所有模型
  - 5 个默认 preset:GPT-4o / Claude 3.5 Sonnet / Gemini 2.5 Pro / 通义千问 VL Max / GLM-4V
  - 默认引擎 `yunwu-qwen-vl-max`,用户手动切换,`localStorage` 记忆上次选择
  - 前端 `useAiParseEngine` composable + 三个入口下拉(批量弹窗 / 详情面板 / 右键菜单)
  - 任务列表行胶囊徽章显示当前任务走的引擎
- P3.7 浏览器插件采集社交指标(50ee4ec + a128e79):
  - V24 `asset` 新增 9 列(like/comment/share/favorite/play_count + author 3 字段 + published_at)
  - 插件 main-world-hook 解析抖音 statistics / 小红书 interact_info
  - 详情面板 M8 数据指标 + M9 作者信息实装

**已完成**（2026-04-14 · 会话 TASK-SETTINGS-AI-MODEL）：
- **系统设置精简 + AI 模型分区迁移**：
  - SettingsLayout 从 6 分区（2 可用 + 4 M5 disabled）精简为 3 分区：工作区 / 存储策略 / **AI 模型**
  - 新建 `AIModelPanel.vue`:语音(腾讯云 ASR 固定 + SecretId/Key + 测试连接) + 视觉(yunwu 5 个 preset radio 卡片列表)
  - 新建后端模块 `settings/AiModelSettingsController/Service/DTO`,数据落 workspace_settings JSONB 的 `aiModel` 子节点
  - pom.xml 引入腾讯云 ASR SDK `tencentcloud-sdk-java-asr:3.1.1288`
  - 新建 `TencentCloudAsrClient` 真连 `DescribeTaskStatus` 做鉴权测试(M3 Pipeline 切换时复用)
  - `AiParseService.resolveEngineCode` 优先级改为:显式参数 > workspace 设置 > yml 默认 > 第一个 available
  - `AssetDetailPanel` / `LibraryPage` 移除"切换引擎"下拉,素材解析统一读系统设置里的默认引擎
- **工作区设置三分区精简**(区域语言 / AI 分析策略 / 功能开关):
  - 排查确认:enableAiAnalysis / enableUrlImport / enableDirectoryWatch / defaultAnalysisLevel / timezone / language **无任何业务代码消费**,是定义了但未接入的死字段
  - 后端删除对应 DTO / Entity / Request 字段,Service.update 改为读取 existing JSON 再覆盖 autoCleanup,避免擦掉同 JSONB 列的 aiModel 子节点
  - 前端 WorkspacePanel 瘦身为 2 卡片:基本信息 + 回收站自动清理
- **批量上传 / URL 导入弹窗 UI 优化**(对齐高保真原型):
  - BatchUploadDialog:保存到文件夹移到顶部、Drop zone 改黄色文件夹图标 + "拖拽文件到这里上传 / 或点击选择文件"、队列行内细进度条 + 状态标签、**添加文件自动开始上传**、footer 改为"取消全部 / 完成"
  - UrlImportDialog:删除顶部平台 chips 行、加说明段、2 列布局(保存到文件夹 + AI 分析只读提示)、绿色成功汇总栏"已解析 N 条有效链接:X 条抖音·Y 条小红书"、删除"清空输入" ghost 按钮、提交按钮"开始导入 (N)"
  - 清理 `UrlImportDialog.vue` / `BatchUploadDialog.vue` 文件尾部历史遗留的 `</content>` / `</invoke>` 工具调用污染(导致 Vue SFC 解析 Invalid end tag)

**进行中**（uncommitted,另开分支处理）：
- 5.1 TipTap AI 脚本生成：`AiGenerateScriptDialog.vue` + `ScriptDraftGenerateRequest.java` + `ScriptService` 扩展 + `ErrorCode` 新增一项 + 插件 detector 小改

**已完成**（2026-04-14 · 会话 TASK-LIST-STYLE-UNIFY + TASK-BATCH-ACTIONS）：
- **脚本/成品/审核三列表页统一顶层风格**(对齐原型 P20 截图):
  - ScriptPage 作为样式基准·补齐 chip 非激活态语义色(`.chip-approved/rejected/conditional` → success/danger/warning)
  - FinalsPage 重写 `.fp-tabs/.fp-tab` 为圆角 999px 胶囊 chip,沿用 `chip-active`(primary-bg 浅底);表头改为 `10px 20px` 透明背景、去大写字母;数据行改 `--c-border-soft`;tab 按 `data-key` 施加语义色
  - ReviewPage 拆分 header 为 3 层:`rv-topbar`(标题 + 搜索 220px)/`rv-tabs`(脚本 / 成片下划线 tab)/`rv-filters`(chips + 右侧 chip-soft 分段);去掉 `rv-list` 外框卡片改边到边 grid;`AppInput` 替换为原生 input
  - 三页共享 padding/边框/chip 规范:`14px 20px` topbar · `12px 20px` 筛选 · `10px 20px` 表头
- **素材悬浮菜单三按钮打通**(BatchActionBar 打标签 / 下载 / 引用到脚本 · 原先 disabled 占位):
  - **打标签**:新建 `BatchTagDialog.vue` 复用 `TagPicker`,调已有 `batchAddTags` 追加写,成功后 toast + clearSelection + refetch
  - **下载**:纯前端循环(上限 10 条),`getAssetDetail` 取 `playbackUrl`(fallback `sourceUrl`),复用既有 `triggerDownload`,每条间隔 300ms 避免浏览器拦截,汇总成功/失败计数
  - **引用到脚本**:新建 `ReferToScriptDialog.vue` 拉 draft 脚本列表(搜索 + 新建空白入口) → `router.push('/script/editor/:id?refAssets=1,2,3')`;`ScriptEditorPage` `watch(scriptData)` 触发 `handleRefAssetsQuery`:`nextTick` 等编辑器挂载 → 光标移到首个 `shotCard` 内 → 逐条 `getAssetDetail` + `editor.chain().insertAssetRef()` 插入 `AssetRefNode`,触发 auto-save · 哨兵 `refAssetsDone` + 清 query 防重复 · 只在 draft/rejected 可编辑时执行
  - BatchActionBar 新增 `downloading` prop + `tag`/`download`/`refer-script` emits

**下一步**：P5 剩余功能完善（TipTap 编辑器 / 审片 / 成品 / 分发 / 数据看板）
