-- ============================================================
-- V9__auth_response_fields.sql
-- M1-Sprint4 TASK-M1-015 提前推进 · auth 响应字段扩展
--
-- 来源:
--   - docs v3.5 最终版「补齐 A · A1 登录」JSON 契约
--   - master.md 待处理遗留项 「auth.http 7 处字段差异」
--
-- 本迁移加 2 列:
--   1. workspace.type            VARCHAR(20) DEFAULT 'team'
--      最终版区分 personal / team(personal=单成员私人空间,team=多成员协作)
--      M1 默认所有 workspace 都是 'team'(项目本身是协作平台,无个人版需求)
--      M2 可按 user_workspace_role.workspaceId 的 COUNT 在 service 层动态推断,
--      但持久化列保留作为产品策略硬覆写入口
--
--   2. user_workspace_role.last_accessed_at  TIMESTAMPTZ NULL
--      用户最近一次切换到该 workspace 的时间(switch-workspace 写入)
--      用于「最近访问」排序(对应 docs v3.5 UX-05 增量,M1-Sprint4 TASK-M1-018)
--      NULL 表示从未切换过 → 老成员看 invitedAt(此处不存,UI 层兜底)
--
-- 不做的事:
--   - 不加 refreshToken 表(独立 OAuth2 token 表是 M1-Sprint5+ 工作量)
--   - 不加 todos / pendingTodos 列(等 M2 task 表上线)
--   - 不动 workspace 表的现有列、不动 RBAC 角色定义
-- ============================================================

ALTER TABLE workspace
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'team';

ALTER TABLE workspace
    ADD CONSTRAINT ck_workspace_type CHECK (type IN ('personal', 'team'));

COMMENT ON COLUMN workspace.type IS 'F1 单组织化 + 最终版 A1:personal/team,M1 默认 team,M2 可由产品策略改写';

ALTER TABLE user_workspace_role
    ADD COLUMN last_accessed_at TIMESTAMPTZ;

COMMENT ON COLUMN user_workspace_role.last_accessed_at IS '用户最近一次 switch 到该 workspace 的时间,UX-05 最近访问排序用,NULL=从未切换';

CREATE INDEX idx_uwr_last_accessed
    ON user_workspace_role(user_id, last_accessed_at DESC NULLS LAST);
