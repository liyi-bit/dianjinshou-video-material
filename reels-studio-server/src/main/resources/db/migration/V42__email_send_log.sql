-- =====================================================================
-- V42__email_send_log.sql
--
-- 邮件发送审计日志(登录码 / 忘记密码 / 换邮箱 / 系统通知)。
--
-- ⚠ 历史背景:本迁移已在远端 PG 应用(installed_on=2026-04-22 09:03,
--    见 flyway_schema_history),但 SQL 文件迟迟未提交回仓库,导致 Flyway
--    启动告警 "Schema has a version (42) that is newer than the latest
--    available migration (41)"。本次 ENV-001 修复:把 DDL 反向 dump 回仓库,
--    保证新人 fresh checkout 跑得起来。
-- =====================================================================

CREATE TABLE IF NOT EXISTS email_send_log (
    id           BIGSERIAL    PRIMARY KEY,
    scene        VARCHAR(32)  NOT NULL,                         -- login/forgot/email-change/notify
    recipient    VARCHAR(255) NOT NULL,
    subject      VARCHAR(255) NOT NULL,
    user_id      BIGINT,                                         -- 匿名场景(未注册邮箱发码)为 NULL
    status       VARCHAR(16)  NOT NULL DEFAULT 'sent',           -- sent/failed
    error_msg    TEXT,
    sent_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE email_send_log              IS '邮件发送审计日志(登录码/忘记密码/换邮箱/系统通知)';
COMMENT ON COLUMN email_send_log.scene       IS '业务场景:login/forgot/email-change/notify';
COMMENT ON COLUMN email_send_log.recipient   IS '收件地址';
COMMENT ON COLUMN email_send_log.user_id     IS '关联用户 ID;匿名场景(如未注册邮箱发码)为 NULL';
COMMENT ON COLUMN email_send_log.status      IS 'sent/failed';

CREATE INDEX IF NOT EXISTS idx_email_send_log_recipient_sent_at
    ON email_send_log (recipient, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_email_send_log_scene_sent_at
    ON email_send_log (scene, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_email_send_log_user_id
    ON email_send_log (user_id) WHERE user_id IS NOT NULL;
