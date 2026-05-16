-- V27 · 团队成员备注
-- 工作区管理员对成员的备注，500 字符内
ALTER TABLE user_workspace_role ADD COLUMN notes VARCHAR(500);
COMMENT ON COLUMN user_workspace_role.notes IS '工作区管理员对成员的备注，500 字符内';
