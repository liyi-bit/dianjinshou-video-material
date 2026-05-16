# Reels Studio · Codex 项目配置

## 项目概览

**Reels Studio** —— 短视频团队全流程协作平台。
核心流程：**素材采集 → AI 解析 → 脚本创作 → 审片 → 成品管理 → 多平台分发 → 数据看板**

### 技术栈

| 层 | 选型 |
|----|------|
| 前端 | Vue 3 + TypeScript + Vite, Pinia, Vue Router 4, @tanstack/vue-query, axios, TipTap, video.js, Konva, ECharts, UnoCSS, vee-validate, dayjs, lucide-vue-next, reka-ui, @floating-ui/vue |
| 后端 | Java 21 + Spring Boot 3.5.0, Sa-Token 1.39, MyBatis(XML + @Select), Flyway, BCrypt, jsqlparser 5.0 |
| 数据库 | PostgreSQL 16+, Redis 7 |
| 对象存储 | 开发环境 MinIO, 生产切 COS/OSS |
| AI | 通义千问 VL（云端 API，唯一启用的 AI 引擎） |
| 视频处理 | FFmpeg / ffprobe |
| 浏览器插件 | Manifest V3 + Vue 3 + CRXJS Vite Plugin |

### 仓库结构

```
reels_studio/
├── AGENTS.md
├── collab/
│   ├── api-contracts/    # API 契约
│   ├── design-system/    # 前端设计规范（金色主题 · 香槟金 + 沉香黑 + 象牙白）
│   └── plans/            # 开发计划
├── reels-studio-server/  # 后端
├── reels-studio-web/     # 前端
└── docs/                 # 开发计划书 + 金色主题迁移包
```

---

## 工作模式

**单人开发，扁平沟通。** 不分角色，不走仪式。

1. 新会话开场：读 `collab/plans/` 下当前活跃计划 → 确认进度
2. 用户说需求 → 我制定计划或直接实现
3. 用户发现问题 → 优先修改，同步更新计划
4. 完成前验证：编译通过 + 功能可用

---

## 实现规范

### 后端
- 统一返回 `Result<T>` / `PageResult<T>`
- 受保护 API 走 `PermissionInterceptor`
- 租户隔离：自动附加 `org_id` + `workspace_id`
- 跨租户资源返回 404（不是 403）
- 错误码 6 位：`{HTTP_STATUS_3位}{SEQ_3位}`
- 数据库变更全部走 Flyway 迁移

### 前端
- API 请求走 `src/api/{module}.ts`
- 路由守卫处理未登录 / 未选工作区
- **设计系统是硬约束**：所有样式必须来自 `collab/design-system/tokens.css` 的 CSS 变量（金色主题 v4.0，2026-04-17 生效）
- 禁止裸十六进制、Tailwind 默认灰/蓝、魔法间距
- **禁止使用旧苹果蓝**（`#0071E3 / #0077ED / #E8F1FE / rgba(0,113,227,…)` 全部已废弃，新主色一律走 `var(--c-primary)` = `#D4AF37` 香槟金）
- 表单控件必须用 `collab/design-system/form-primitives.md` 定义的 primitive 组件
- 每次写 UI 前读 `collab/design-system/DESIGN.md` + `anti-slop.md`
- 品牌时刻（logo / 登录页 / 主按钮）可用 `var(--grad-gold-metal)` 金属渐变，全站不超过 5 处
- 深色区域（顶栏 / 登录面板）底色走 `var(--c-ink)` 沉香黑，文字 `var(--c-ink-text)` 米金
- lucide-vue-next 图标 `:stroke-width="1.5"`

### AI 解析
- **只启用通义千问 VL API**（`QianwenVlEngine`）
- 本地 Whisper / 其他引擎代码保留但不执行
- 入口：`POST /api/v1/assets/{id}/ai-parse` + `/ai-parse/batch`

---

## 关键业务规则

- **素材状态字段**：AI 分析用 `analysisStatus`，人工拉片用 `reviewStatus`，禁止 `analyzeStatus`
- **AI 解析全部手动触发**，上传后只跑 P0（ffprobe + 缩略图），P1/P2 用户手动发起
- **URL 粘贴导入是永远的兜底**，插件是增强体验
- **一级导航不要动**：仪表盘 / 素材库 / 脚本 / 审片 / 成品 / 分发 / 数据
- 素材库四层：workspace → library → folder → asset

---

## Git 提交约定

- commit message **全中文**，允许 `be:` / `fe:` / `全栈:` 等分类前缀
- 禁止英文动词开头（fix/feat/chore）
- `git add` 只加具体文件路径，禁止 `-A` / `.`
- Co-Authored-By 行保留英文

---

## 文档加载

需要查模块细节时：
- `docs/Reels-Studio-v3_5-最终版-开发计划书.md` — 用 Grep 按章节定位，不要全文读
- `collab/design-system/DESIGN.md` — 前端设计圣经（金色主题）
- `collab/design-system/tokens.css` — CSS token 唯一权威源
- `collab/design-system/anti-slop.md` — 反模式清单，写 UI 前必看
- `docs/gold-theme-kit/` — 金色主题迁移包（历史参考，改造已完成）

> **2026-04-17 重大变更**：旧苹果蓝主题及其高保真原型图已全部废弃并从仓库删除。任何设计参考一律以 `collab/design-system/` 为准。
