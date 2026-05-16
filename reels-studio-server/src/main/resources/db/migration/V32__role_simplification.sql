-- V32__role_simplification.sql
-- 将 6 角色体系精简为 3 角色：org_admin / creator / reviewer

-- ① 先迁移存量数据（必须在约束修改前）
UPDATE user_workspace_role SET role = 'org_admin' WHERE role IN ('ws_admin', 'operator');
UPDATE user_workspace_role SET role = 'creator'   WHERE role = 'editor';

-- ② 修改 CHECK 约束（V1 中原始约束名为 ck_uwr_role）
ALTER TABLE user_workspace_role
    DROP CONSTRAINT ck_uwr_role;
ALTER TABLE user_workspace_role
    ADD CONSTRAINT ck_uwr_role
    CHECK (role IN ('org_admin', 'creator', 'reviewer'));

-- ③ 清空旧权限映射，重写新矩阵
DELETE FROM role_permission;

-- org_admin（全部 22 项）
INSERT INTO role_permission (role, permission) VALUES
    ('org_admin', 'org:manage'),
    ('org_admin', 'workspace:create'),
    ('org_admin', 'workspace:manage'),
    ('org_admin', 'member:manage'),
    ('org_admin', 'role:assign'),
    ('org_admin', 'system:settings'),
    ('org_admin', 'audit:view'),
    ('org_admin', 'library:manage'),
    ('org_admin', 'asset:capture'),
    ('org_admin', 'asset:upload'),
    ('org_admin', 'asset:delete'),
    ('org_admin', 'ai:use'),
    ('org_admin', 'breakdown:annotate'),
    ('org_admin', 'script:create'),
    ('org_admin', 'script:edit'),
    ('org_admin', 'script:view'),
    ('org_admin', 'review:submit'),
    ('org_admin', 'review:script'),
    ('org_admin', 'review:video'),
    ('org_admin', 'final:upload'),
    ('org_admin', 'analytics:view'),
    ('org_admin', 'publish:deploy');

-- creator（11 项）
INSERT INTO role_permission (role, permission) VALUES
    ('creator', 'asset:capture'),
    ('creator', 'asset:upload'),
    ('creator', 'asset:delete'),
    ('creator', 'ai:use'),
    ('creator', 'breakdown:annotate'),
    ('creator', 'script:create'),
    ('creator', 'script:edit'),
    ('creator', 'script:view'),
    ('creator', 'review:submit'),
    ('creator', 'final:upload'),
    ('creator', 'analytics:view');

-- reviewer（8 项）
INSERT INTO role_permission (role, permission) VALUES
    ('reviewer', 'asset:capture'),
    ('reviewer', 'asset:upload'),
    ('reviewer', 'ai:use'),
    ('reviewer', 'breakdown:annotate'),
    ('reviewer', 'script:view'),
    ('reviewer', 'review:script'),
    ('reviewer', 'review:video'),
    ('reviewer', 'analytics:view');
