# API 契约总目录

> 后端是契约的唯一作者。前端和测试**只读**。修改 stable 契约前必须在 `collab/handoff/` 广播。

## 状态约定

- `draft` — 设计中,前端可以基于此 mock,但字段可能变
- `stable` — 已实现且联调通过,前端按此对接,改动需广播
- `deprecated` — 即将下线,标注替代契约

## 契约清单

| 模块 | 文件 | 状态 | 关联 TASK | 后端负责人 | 最后更新 |
|------|------|------|-----------|------------|----------|
| auth & workspace | [auth.http](./auth.http) | **stable** | TASK-M1-002 + M1-015 字段补齐 | be | 2026-04-11 |
| library          | [library.http](./library.http) | **stable** | TASK-M1-007 | be | 2026-04-10 |
| folder           | [folder.http](./folder.http)   | **stable** | TASK-M1-007 | be | 2026-04-10 |
| asset(列表)     | [asset.http](./asset.http)     | **stable** | TASK-M1-007 / M1-010 详情 | be | 2026-04-11 |
| asset-upload     | [asset-upload.http](./asset-upload.http) | **stable** | TASK-M1-008 + EXT-MVP E5 §4 | be | 2026-04-11 |
| asset-ai-parse   | [asset-ai-parse.http](./asset-ai-parse.http) | **stable** | TASK-M1-019(调整 4 反转) | be | 2026-04-11 |
| settings         | [settings.http](./settings.http) | **stable** | TASK-M1-016(BE 实装闭环 curl 42/42) | be | 2026-04-11 |
| team             | [team.http](./team.http) | **stable** | TASK-M1-015(BE 实装闭环 curl 36/36) | be | 2026-04-11 |
| notifications    | [notifications.http](./notifications.http) | **stable** | TASK-M1-017(BE 实装闭环 curl 32/32) | be | 2026-04-11 |
| dashboard        | [dashboard.http](./dashboard.http) | **stable** | TASK-M1-018(BE 实装闭环 curl 33/33 · Sprint4 BE 全闭环) | be | 2026-04-11 |
| script           | [script.http](./script.http) | **stable** | TASK-M2-002(8 端点 · curl 76/76)+ M2-007 补全 submit-review reviewId 返真值 | be | 2026-04-11 |
| review           | [review.http](./review.http) | **stable** | TASK-M2-007(9 REST + 1 WS · BE 实装闭环 curl 77/77 · 全基线 337/337 零回归) | be | 2026-04-11 |
| finals           | [finals.http](./finals.http) | **stable** | TASK-M2-011(7 端点 · BE 实装闭环 curl 48/48 · 全基线 373+48/421 零回归) | be | 2026-04-12 |

<!-- 模板:
| auth | auth.http | stable | TASK-M1-002 | be | 2026-04-10 |
| library | library.http | draft | TASK-M1-007 | be | 2026-04-10 |
-->

## 命名约定

- 一个模块一个文件,例如 `auth.http`、`library.http`、`asset.http`、`script.http`
- 复杂模块用 `{module}.openapi.yaml`
- 每个文件顶部必须有:
  ```
  ### Module: auth
  ### Status: draft | stable | deprecated
  ### Last-updated: YYYY-MM-DD
  ### Related TASK: TASK-M1-002
  ```
