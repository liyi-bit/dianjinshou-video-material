-- ============================================================
-- V12__notification_schema.sql
-- M1-Sprint4 TASK-M1-017 通知系统 · DDL
--
-- 来源:
--   - collab/api-contracts/notifications.http(draft 契约)
--   - collab/plans/M1-Sprint4.md TASK-M1-017
--
-- 本迁移:
--   1. 新建 notification 表(站内信)
--   2. 索引:按 (user_id, read_at, created_at) 优化未读查询
--
-- 不做的事:
--   - 不做飞书 Bot 状态表(M1 降级 noop,M2+ 再建 feishu_notification_log)
--   - 不做通知规则表(M5 优化子页)
--   - 不做订阅/推送 token 表(M2+ 推送集成时再加)
--
-- 租户隔离策略:
--   - notification.user_id 是"收件人"主键(用户只看自己的)
--   - notification.workspace_id 过滤:用户切 workspace 时只看当前 ws 的通知
--   - workspace_id IS NULL = 组织级全局通知(所有 ws 下都能看到)
--   - notification.org_id 用于 TenantSqlRewriter 统一过滤
-- ============================================================

CREATE TABLE notification (
    id             BIGSERIAL PRIMARY KEY,
    org_id         BIGINT NOT NULL REFERENCES organization(id),
    workspace_id   BIGINT REFERENCES workspace(id),     -- NULL = 组织级全局通知
    user_id        BIGINT NOT NULL REFERENCES user_account(id),

    -- 分类
    type           VARCHAR(20) NOT NULL,                 -- 'review'|'capture'|'system'|'mention'

    -- 内容
    title          VARCHAR(200) NOT NULL,
    body           TEXT NOT NULL DEFAULT '',             -- M1 纯文本,M2+ 富文本/markdown
    link           VARCHAR(500),                         -- 前端路由,如 /library/asset/123
    redirect_uri   VARCHAR(500),                         -- D5:外部来源点击回跳 URL
    payload        JSONB NOT NULL DEFAULT '{}'::jsonb,   -- 额外元数据(assetId/reviewerId 等)

    -- 状态
    read_at        TIMESTAMPTZ,                          -- NULL = 未读
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT ck_notification_type CHECK (type IN ('review', 'capture', 'system', 'mention'))
);

COMMENT ON TABLE notification IS 'M1-017 站内信 · 飞书 Bot 集成 M1 降级 noop';
COMMENT ON COLUMN notification.workspace_id IS 'NULL = 组织级全局,非 NULL = workspace 维度';
COMMENT ON COLUMN notification.read_at IS 'NULL = 未读';
COMMENT ON COLUMN notification.redirect_uri IS 'D5:外部来源(飞书/邮件)点击回跳 URL';

-- 主要索引:用户未读查询
-- WHERE user_id = ? AND read_at IS NULL AND (workspace_id = ? OR workspace_id IS NULL)
-- ORDER BY created_at DESC
CREATE INDEX idx_notification_user_unread
    ON notification(user_id, read_at, created_at DESC);

CREATE INDEX idx_notification_user_ws_created
    ON notification(user_id, workspace_id, created_at DESC);

-- 按类型过滤(tab 切换)
CREATE INDEX idx_notification_user_type_created
    ON notification(user_id, type, created_at DESC);
