-- ============================================================
-- V13__workspace_updated_at.sql
-- M1-Sprint4 TASK-M1-016 系统设置 实装阶段发现的 schema 补齐
--
-- 背景:
--   V1 schema 里 workspace 表漏了 updated_at 列(organization / user_account 等都有),
--   导致 M1-016 PUT /settings/workspace 实装 UPDATE 语句无法写回时间戳,
--   SELECT 里引用 workspace.updated_at 也直接 PG 报错 42703 column not exist。
--
--   workspace.type 列已由 V9__auth_response_fields.sql 加过,本迁移只补 updated_at。
--
-- 本迁移:
--   1. workspace 表加 updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
--
-- 说明:
--   - 不加 trigger;updated_at 由应用层手动更新(WorkspaceSettingsMapper.updateSettings
--     显式 `SET updated_at = NOW()`),避免隐藏副作用
--   - 既有行默认 NOW(),不做历史回填(精确 updated_at 对于老数据无意义)
-- ============================================================

ALTER TABLE workspace
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

COMMENT ON COLUMN workspace.updated_at IS 'M1-016 应用层手动更新 · 主要供 settings 端点回写 updated_at';
