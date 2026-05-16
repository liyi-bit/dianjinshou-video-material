# Reels Studio 源码交付运行指南

> 目标读者：拿到源码的最终用户，以及用户自己的 Codex + GPT-5.5 编程代理。  
> 目标：让 Codex 读取本文后，能快速理解项目能力、准备本地依赖、启动前后端与插件，并完成基础可用性验证。

---

## 1. 给 Codex 的第一条提示词

把源码交给 Codex 后，建议先发送下面这段：

```text
请先阅读 AGENTS.md 和 docs/Codex快速运行功能文档.md。
这是 Reels Studio 短视频团队协作平台，包含 Spring Boot 后端、Vue 前端和 Chrome 插件。
你的任务是帮我在本机跑起来：检查 Java/Node/Docker/FFmpeg，准备 PostgreSQL+Redis+MinIO，创建本地 application-local.yml，启动后端、前端，并用 /api/health 和登录页验证。
不要使用生产配置里的真实密钥；如果发现 application-quanyu.yml 或其他生产配置，请只作为字段参考，不要连接其中的服务器。
```

---

## 2. 项目功能概览

Reels Studio 是短视频团队全流程协作平台，主线流程是：

```text
素材采集 -> AI 解析 -> 脚本创作 -> 审片 -> 成品管理 -> 多平台分发 -> 数据看板
```

当前源码包含三块应用：

| 目录 | 作用 | 技术栈 |
|---|---|---|
| `reels-studio-server/` | 后端 API、权限、租户隔离、素材、AI 任务、审片、成品等业务 | Java 21 + Spring Boot 3.5 + MyBatis + Flyway |
| `reels-studio-web/` | Web 管理端 | Vue 3 + TypeScript + Vite + Pinia + Vue Router |
| `reels-studio-extension/` | Chrome 浏览器插件，用于网页视频素材采集 | Manifest V3 + Vue 3 + CRXJS |

已实现的主要模块：

| 模块 | 能力 |
|---|---|
| 登录 / 工作区 | Sa-Token 登录、工作区选择、角色权限 |
| 素材库 | 素材库、文件夹树、上传、URL 导入、标签、筛选、批量操作 |
| AI 解析 | 手动触发 P0/P1/P2 解析、任务队列、进度、结果展示 |
| 脚本 | 脚本列表、编辑器、版本、素材引用、AI 生成入口 |
| 审片 | 脚本/成片审片、评论、结论、实时协作基础 |
| 成品 | 成品创建、详情、状态流转、关联素材 |
| 团队 / 通知 / 设置 | 成员、通知中心、存储策略、AI 模型设置 |
| 浏览器插件 | 检测网页视频 URL，一键导入到素材库 |

关键业务规则：

- AI 分析状态字段是 `analysisStatus`，人工拉片状态字段是 `reviewStatus`。
- AI 解析必须手动触发，上传后只做基础媒体处理。
- AI 视觉解析统一走通义千问 VL / 云雾 OpenAI 兼容接口配置，不启用本地 Whisper。
- 素材层级是 `workspace -> library -> folder -> asset`。
- 前端设计系统以 `collab/design-system/` 为准，主色是香槟金 `var(--c-primary)`。

---

## 3. 本地环境要求

| 依赖 | 建议版本 | 检查命令 |
|---|---:|---|
| Java | 21+ | `java -version` |
| Node.js | 20+ 更稳，18+ 可尝试 | `node -v` |
| npm | 随 Node 安装 | `npm -v` |
| Docker Desktop | 最新稳定版 | `docker version` |
| FFmpeg / ffprobe | 任意现代版本，需在 PATH 中 | `ffmpeg -version` / `ffprobe -version` |
| Chrome / Edge | 支持 Manifest V3 | 浏览器扩展页可加载未打包扩展 |

注意：数据库迁移 `V7__enable_pgvector.sql` 会执行 `CREATE EXTENSION vector`，所以 PostgreSQL 镜像建议使用 `pgvector/pgvector:pg16`。

---

## 4. 源码交付清单

建议交付这些源码目录和文件：

| 路径 | 是否交付 | 说明 |
|---|---|---|
| `AGENTS.md` | 是 | Codex 项目规则 |
| `docs/` | 是 | 运行指南、开发计划、主题资料 |
| `collab/` | 是 | API 契约、设计系统、计划 |
| `reels-studio-server/` | 是 | 后端源码 |
| `reels-studio-web/` | 是 | Web / Electron 前端源码 |
| `reels-studio-extension/` | 是 | Chrome 插件源码 |
| `README.md` | 可选 | 旧版说明可能有编码问题，优先看本文 |
| `docker-compose.yml` | 可选 | 只包含前后端容器，不包含 PG/Redis/MinIO |

不要交付，或交付前必须清理：

| 路径 | 原因 |
|---|---|
| `.git/` | 包含完整提交历史，不适合普通源码交付 |
| `.idea/` | 本机 IDE 配置 |
| `target/` | 构建产物、本机 runtime、日志、临时文件 |
| `node_modules/` | 依赖目录，应由用户 `npm install` 重新安装 |
| `dist/` | 构建产物，应由用户本地构建 |
| `dump.rdb` | Redis 数据快照 |
| `application-quanyu.yml` | 含生产环境地址和密钥，必须移除或模板化 |
| `reels-studio-server/src/main/resources/application-quanyu.yml` | 同上 |
| `deploy.ps1` / `deploy-quanyu.ps1` / `docker-compose.quanyu.yml` | 生产部署脚本和生产拓扑，外发前需确认是否允许 |
| `reels-studio-web/.env.quanyu` / `reels-studio-extension/.env.quanyu` | 生产域名配置，外发前需确认 |

推荐交付前生成干净压缩包，而不是直接压整个工作目录：

```powershell
# 示例：先复制需要交付的目录，再手动确认敏感文件已移除
mkdir reels-studio-delivery
Copy-Item AGENTS.md,README.md -Destination reels-studio-delivery
Copy-Item docs,collab,reels-studio-server,reels-studio-web,reels-studio-extension -Destination reels-studio-delivery -Recurse
```

---

## 5. 准备本地基础服务

仓库自带的 `docker-compose.yml` 主要用于打包运行前后端，不会自动拉起 PostgreSQL、Redis、MinIO。首次本地开发建议单独启动这三个基础服务。

在仓库根目录创建一个本地文件 `docker-compose.local-infra.yml`，内容如下：

```yaml
services:
  postgres:
    image: pgvector/pgvector:pg16
    container_name: reels-postgres
    environment:
      POSTGRES_DB: reels_studio
      POSTGRES_USER: reels
      POSTGRES_PASSWORD: reels_dev_password
    ports:
      - "5432:5432"
    volumes:
      - reels_pg_data:/var/lib/postgresql/data

  redis:
    image: redis:7
    container_name: reels-redis
    command: ["redis-server", "--requirepass", "reels_redis_password"]
    ports:
      - "6379:6379"
    volumes:
      - reels_redis_data:/data

  minio:
    image: minio/minio:latest
    container_name: reels-minio
    command: server /data --console-address ":9001"
    environment:
      MINIO_ROOT_USER: minioadmin
      MINIO_ROOT_PASSWORD: minioadmin
    ports:
      - "9000:9000"
      - "9001:9001"
    volumes:
      - reels_minio_data:/data

volumes:
  reels_pg_data:
  reels_redis_data:
  reels_minio_data:
```

启动：

```powershell
docker compose -f docker-compose.local-infra.yml up -d
```

MinIO 需要创建 bucket：

1. 打开 `http://localhost:9001`
2. 登录：`minioadmin / minioadmin`
3. 创建 bucket：`reels-assets`

---

## 6. 无 Docker 的本机 runtime 方案

如果用户机器没有 Docker，可以使用本机安装的 PostgreSQL / Redis / MinIO / FFmpeg。当前开发机验证过的组合是：

| 服务 | 可用来源 |
|---|---|
| Java 21 | `C:\Program Files\Microsoft\jdk-21.0.10.7-hotspot` |
| PostgreSQL 16 | `target/local-runtime/postgresql` |
| Redis 兼容服务 | `C:\Program Files\Memurai\memurai.exe` |
| MinIO | `target/local-runtime/downloads/minio.exe` |
| FFmpeg | `target/local-runtime/ffmpeg/bin` |

启动示例：

```powershell
$root = "D:\360Downloads\IdeaProjects\video_material"
$rt = Join-Path $root "target\local-runtime"

Start-Process -FilePath (Join-Path $rt "postgresql\bin\pg_ctl.exe") `
  -ArgumentList @("start","-D",(Join-Path $rt "pgdata"),"-l",(Join-Path $rt "postgres.log")) `
  -WorkingDirectory $root -WindowStyle Hidden

Start-Process -FilePath "C:\Program Files\Memurai\memurai.exe" `
  -ArgumentList @("--port","6379") `
  -WorkingDirectory $root -WindowStyle Hidden

Start-Process -FilePath (Join-Path $rt "downloads\minio.exe") `
  -ArgumentList @("server",(Join-Path $rt "minio-data"),"--console-address",":9001") `
  -WorkingDirectory $root -WindowStyle Hidden
```

如果没有 `target/local-runtime`，仍推荐使用上一节 Docker 方案；`target/` 是本机临时目录，不建议作为源码交付内容。

---

## 7. 后端配置与启动

在 `reels-studio-server/src/main/resources/` 下创建 `application-local.yml`。Docker 方案示例：

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/reels_studio
    username: reels
    password: reels_dev_password
  data:
    redis:
      host: localhost
      port: 6379
      password: reels_redis_password
      timeout: 5000

reels:
  storage:
    active: minio
    minio:
      endpoint: http://localhost:9000
      bucket: reels-assets
      access-key: minioadmin
      secret-key: minioadmin
      public-base-url: http://localhost:9000/reels-assets

  ai:
    ffmpeg:
      binary: ffmpeg
      probe-binary: ffprobe
      process-timeout-seconds: 600
      work-dir: target/ai-work
    worker:
      enabled: true
      stream-publish: true
    yunwu:
      api-key: ""
      base-url: https://yunwu.ai/v1
    vision:
      default-engine: qwen-vl-max-latest
      stub-available: false
      video-url-mode: false
      video-url-fps: 2.0
    speech:
      engine: tencent-cloud-asr
      secret-id: ""
      secret-key: ""
```

启动后端：

```powershell
cd reels-studio-server
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.10.7-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

macOS / Linux：

```bash
cd reels-studio-server
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

验证后端：

```powershell
Invoke-RestMethod http://localhost:8080/api/health
```

期望返回中包含：

```json
{
  "code": 0,
  "data": {
    "status": "UP",
    "service": "reels-studio-server"
  }
}
```

首次启动时 Flyway 会自动建表并写入种子数据。

---

## 8. 前端启动

前端开发服务器端口固定为 `5174`，并把 `/api` 代理到 `http://localhost:8080`。

```powershell
cd reels-studio-web
npm install
npm run dev
```

打开：

```text
http://localhost:5174
```

默认开发账号：

| 邮箱 | 密码 | 说明 |
|---|---|---|
| `admin@reels.local` | `Admin@123456` | 默认超管，位于 `WS-00001` |
| `creator@reels.local` | `Creator@123456` | creator 测试账号，位于 `WS-00002` |
| `reviewer@reels.local` | `Reviewer@123456` | reviewer 测试账号，位于 `WS-00001` |

登录后如果要求选择工作区，选默认工作区即可。

---

## 9. 桌面端启动与本地接口

桌面端基于 `reels-studio-web/electron/`。开发模式下建议先启动 Web Vite，再启动 Electron 指向本地 Vite：

```powershell
cd reels-studio-web
npm run dev

# 新终端
$env:VITE_DEV_SERVER_URL = "http://localhost:5174"
.\node_modules\.bin\electron.cmd .
```

如果要构建桌面安装包，确认 `reels-studio-web/.env.electron` 指向本地后端：

```env
VITE_API_BASE_URL=http://localhost:8080/api
VITE_APP_TITLE=Reels Studio
```

不要让桌面端 `.env.electron` 指向生产 IP，否则本地登录和素材接口会跑到远程服务。

---

## 10. 浏览器插件启动

插件用于在网页上检测视频素材，并导入 Reels Studio。

```powershell
cd reels-studio-extension
npm install
npm run dev
```

插件开发服务器端口：

- Vite：`5180`
- HMR：`5181`

加载插件：

1. 打开 Chrome / Edge 的扩展管理页：`chrome://extensions/`
2. 开启开发者模式
3. 点击“加载已解压的扩展程序”
4. 选择 `reels-studio-extension/dist/`

默认连接地址：

| 配置 | 默认值 |
|---|---|
| 主站 | `http://localhost:5174` |
| 后端 | `http://localhost:8080` |

如需修改插件连接地址，可在 `reels-studio-extension/` 下新增 `.env`：

```env
VITE_MAIN_SITE=http://localhost:5174
VITE_BACKEND_BASE=http://localhost:8080
```

---

## 11. 推荐验证路径

按这个顺序验证，最容易定位问题：

1. 基础服务：`docker ps` 能看到 `reels-postgres`、`reels-redis`、`reels-minio`。
2. 后端健康检查：`http://localhost:8080/api/health` 返回 `UP`。
3. 前端登录页：`http://localhost:5174/login` 能打开。
4. 使用 `admin@reels.local / Admin@123456` 登录。
5. 进入素材库，确认能看到默认素材库和文件夹。
6. 上传一个小视频，确认素材入库。
7. 若配置了 AI Key，手动触发 AI 解析，观察任务进度和解析结果。
8. 可选：加载浏览器插件，在公开视频网页上检测 URL 并导入。

---

## 12. 常见问题

### 排障记录维护约定

后续只要 Codex 在本机启动、联调、修改配置或修复问题时遇到新坑，必须同步补充到本节。推荐格式：

```text
### 现象或报错摘要

原因：一句话说明根因。
解决：给出可直接执行或可直接检查的步骤。
验证：说明修完后用哪个 URL、命令或页面确认。
涉及文件：列出关键文件路径。
```

不要把真实密钥、SSH 密码、服务器私钥、生产数据库地址写进本文。文档里只写字段名、配置路径和占位符，例如 `<YUNWU_API_KEY>`、`<TENCENT_SECRET_ID>`。

### 网页端接口地址是多少

本地 Web 地址是：

```text
http://localhost:5174
```

本地后端地址是：

```text
http://localhost:8080
```

前端代码通过 Vite 代理访问 API：浏览器里看到的请求通常是 `/api/...`，由 `reels-studio-web/vite.config.ts` 转发到 `http://localhost:8080`。所以本地 API 基础地址可以理解为：

```text
http://localhost:8080/api
```

验证：

```powershell
Invoke-RestMethod http://localhost:8080/api/health
```

### 不要用生产配置跑本地

如果看到 `application-quanyu.yml`、`.env.quanyu`、`.env.production`、`docker-compose.quanyu.yml` 或部署脚本，它们只能作为字段参考。不要直接用这些配置启动本地服务，也不要连接其中的服务器、数据库、Redis、对象存储或短信服务。

本地统一使用：

```text
reels-studio-server/src/main/resources/application-local.yml
```

启动后端时明确指定：

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

### 提取口播稿报 `[500009] 腾讯云 ASR 凭证未配置`

原因：P1 口播稿提取走腾讯云 ASR，不走云雾 API Key。缺少 `reels.ai.speech.secret-id` / `secret-key` 时，后端会认为 ASR 凭证未配置。

解决：在 `application-local.yml` 中配置本地临时凭证，或登录后进入“系统设置 -> AI 模型”填写 ASR 凭证。不要把生产密钥写进文档或提交到源码。

```yaml
reels:
  ai:
    speech:
      engine: tencent-cloud-asr
      secret-id: "<TENCENT_SECRET_ID>"
      secret-key: "<TENCENT_SECRET_KEY>"
```

验证：重启后端，再触发素材的 P1 口播稿提取；如果仍失败，先检查当前是否确实使用 `local` profile。

### 提取口播稿和脚本生成的密钥不是同一个

口播稿提取使用腾讯云 ASR：

```text
reels.ai.speech.secret-id
reels.ai.speech.secret-key
```

视觉解析和脚本生成使用云雾 OpenAI 兼容网关：

```text
reels.ai.yunwu.api-key
reels.ai.yunwu.base-url
```

所以看到“ASR 凭证未配置”时，不要只检查云雾 API Key；看到“云雾 API Key 未配置”时，也不要只检查腾讯云 ASR。

### 下载视频失败 `[500006] 视频下载超时`

常见原因：插件采集到的 `directUrl` 是短时效 CDN 直链，等待太久后会过期；也可能是目标 CDN 对当前网络无响应。

优先解决：

1. 回到原视频页刷新。
2. 重新用插件采集，让插件拿到新的 `directUrl`。
3. 立即触发导入或解析，避免直链过期。
4. 如果是抖音 / 小红书 / B 站这类 SPA 页面，确认插件能拿到新的播放直链；必要时配置 yt-dlp 和 cookies 后再重试。

如果多次稳定卡在超时，可检查后端下载超时常量：

```text
reels-studio-server/src/main/java/com/reels/module/ai/AssetMediaFetcher.java
```

验证：重新采集后观察任务进度，确认不再停在视频下载阶段。

### 有部署脚本但不要自动部署

仓库可能包含生产部署脚本或生产 compose 文件，例如：

```text
deploy.ps1
deploy-quanyu.ps1
docker-compose.quanyu.yml
```

这些文件只能用于确认部署思路。除非用户明确要求部署并提供服务器信息，否则不要执行部署脚本，不要尝试 SSH 登录服务器，也不要在项目中搜索或使用 SSH 密码、私钥。

如果后续真的要部署，先单独整理部署计划，确认目标服务器、域名、数据库、对象存储、短信、AI Key 和回滚方式，再执行。

### 后端启动时报 `CREATE EXTENSION vector` 失败

原因：PostgreSQL 没安装 pgvector。  
解决：使用 `pgvector/pgvector:pg16` 镜像，或在数据库服务器安装 pgvector 扩展后重建库。

### `java -version` 是 1.8

项目必须使用 Java 21。Windows 可临时指定：

```powershell
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.10.7-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
```

### 本机没有 Docker

可以使用“无 Docker 的本机 runtime 方案”，但它依赖本机已经准备好 PostgreSQL、Redis 兼容服务、MinIO 和 FFmpeg。给最终用户交付时，更推荐 Docker 方案，因为 `target/local-runtime` 不应随源码交付。

### 后端连接不上 Redis

检查 `application-local.yml` 中 Redis 密码是否和 Docker 启动参数一致。本文示例密码是 `reels_redis_password`。

### 上传素材失败或 MinIO 报 bucket 不存在

确认 MinIO 控制台里已经创建 `reels-assets` bucket。  
控制台地址：`http://localhost:9001`。

### 缩略图、视频信息、AI 处理失败

先检查：

```powershell
ffmpeg -version
ffprobe -version
```

二者必须能在当前终端直接执行。

### 前端请求 404 或无法登录

确认：

- 后端运行在 `http://localhost:8080`
- 前端运行在 `http://localhost:5174`
- `reels-studio-web/vite.config.ts` 里的代理目标仍是 `http://localhost:8080`
- 浏览器控制台请求路径应该是 `/api/...`

### 插件加载后无法连接平台

确认插件 `.env` 里的：

```env
VITE_MAIN_SITE=http://localhost:5174
VITE_BACKEND_BASE=http://localhost:8080
```

修改后重新执行 `npm run dev`，并在扩展页点击刷新。

---

## 13. 给接手 Codex 的代码阅读路线

建议 Codex 按下面顺序读代码，不要一开始全文扫描：

1. `AGENTS.md`：项目约束、设计系统、AI 引擎规则。
2. `docs/Codex快速运行功能文档.md`：启动和验证。
3. `collab/api-contracts/_index.md`：API 契约索引。
4. `reels-studio-server/src/main/resources/application.yml`：默认后端配置。
5. `reels-studio-server/src/main/resources/db/migration/`：数据库结构和种子账号。
6. `reels-studio-web/vite.config.ts` 与 `reels-studio-web/src/api/http.ts`：前端代理和鉴权头。
7. `reels-studio-extension/vite.config.ts`：插件连接地址和权限。

如果要改 UI，必须先读：

- `collab/design-system/DESIGN.md`
- `collab/design-system/tokens.css`
- `collab/design-system/anti-slop.md`
- `collab/design-system/form-primitives.md`

---

## 14. 交付前安全清单

把源码发给外部用户前，务必检查：

- 不要把真实生产数据库、Redis、MinIO、AI、腾讯云密钥交付给用户。
- `application-quanyu.yml` 这类生产配置只能作为字段参考，建议改成模板或从交付包中移除。
- `.env.production`、`.env.quanyu` 中如包含真实域名或服务器 IP，请确认是否允许暴露。
- 本地运行请统一使用 `application-local.yml`，不要直接使用 `quanyu` profile。

---

## 15. 一句话启动总览

```powershell
# 1. 启动 PG/Redis/MinIO
docker compose -f docker-compose.local-infra.yml up -d

# 2. 启动后端
cd reels-studio-server
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"

# 3. 新终端启动前端
cd reels-studio-web
npm install
npm run dev

# 4. 打开
# http://localhost:5174
```
