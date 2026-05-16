-- ============================================================
-- V33__workspace_soft_delete.sql
-- 工作区软删除支持
--
-- workspace 表从 V1 起没有 is_deleted 列。
-- 本迁移补加该列，为工作区删除接口提供软删除能力。
-- ============================================================

ALTER TABLE workspace
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_workspace_not_deleted
    ON workspace(org_id, is_deleted) WHERE is_deleted = FALSE;

COMMENT ON COLUMN workspace.is_deleted IS '软删除标志，TRUE 表示已删除';
