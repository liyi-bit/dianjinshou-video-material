-- ============================================================
-- V2__seed_data.sql
-- TASK-M1-001 · 种子数据
--
-- 内容:
--   1. 1 个系统超级管理员账号(is_super_admin=true)
--   2. 1 个组织 ORG-00001
--   3. 1 个工作区 WS-00001
--   4. 超管 → 工作区 org_admin 角色关联
--   5. 22 项权限 × 6 个角色的完整映射(共 66 行)
--
-- 默认超管凭据(dev 环境,生产必须改):
--   email:    admin@reels.local
--   password: Admin@123456
--
-- BCrypt 哈希通过 pgcrypto.crypt('x', gen_salt('bf', 12)) 生成
-- ============================================================

-- 1. 超级管理员
INSERT INTO user_account
    (user_id, email, password_hash, display_name, status, is_super_admin)
VALUES
    ('USR-00001',
     'admin@reels.local',
     crypt('Admin@123456', gen_salt('bf', 12)),
     '系统超级管理员',
     'active',
     TRUE);

-- 2. 默认组织(owner = 超管)
INSERT INTO organization
    (org_id, name, industry, plan, max_members, max_storage_gb, owner_id)
VALUES
    ('ORG-00001',
     '默认组织',
     'default',
     'enterprise',
     100,
     1000,
     (SELECT id FROM user_account WHERE user_id = 'USR-00001'));

-- 3. 默认工作区
INSERT INTO workspace
    (workspace_id, org_id, name, description, created_by)
VALUES
    ('WS-00001',
     (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
     '默认工作区',
     '首个工作区,用于系统初始化',
     (SELECT id FROM user_account WHERE user_id = 'USR-00001'));

-- 4. 超管加入默认工作区,角色 org_admin
INSERT INTO user_workspace_role
    (user_id, workspace_id, org_id, role)
VALUES
    ((SELECT id FROM user_account  WHERE user_id     = 'USR-00001'),
     (SELECT id FROM workspace     WHERE workspace_id = 'WS-00001'),
     (SELECT id FROM organization  WHERE org_id      = 'ORG-00001'),
     'org_admin');

-- ------------------------------------------------------------
-- 5. 角色-权限 映射
--
-- 权限字典(22 项,来自计划书 2271-2294 行的权限矩阵):
--   org:manage          管理组织设置
--   workspace:create    创建/删除工作区
--   workspace:manage    管理工作区设置
--   member:manage       邀请/移除成员
--   role:assign         分配角色
--   library:manage      创建/删除素材库
--   asset:capture       采集素材
--   asset:upload        上传素材
--   asset:delete        删除素材(creator 限「仅自己的」,由拦截器运行时校验)
--   script:create       创建脚本
--   script:edit         编辑脚本(creator 限「仅自己的」)
--   script:view         查看脚本(editor 只读,由 service 层保障)
--   review:submit       提交审核
--   review:script       审核脚本
--   review:video        审核成片
--   final:upload        上传成片
--   publish:deploy      发布到平台
--   analytics:view      查看数据看板
--   audit:view          查看审计日志
--   ai:use              AI 功能(付费)
--   breakdown:annotate  拉片标注
--   system:settings     系统设置
-- ------------------------------------------------------------

-- org_admin: 全部 22 项
INSERT INTO role_permission (role, permission) VALUES
    ('org_admin', 'org:manage'),
    ('org_admin', 'workspace:create'),
    ('org_admin', 'workspace:manage'),
    ('org_admin', 'member:manage'),
    ('org_admin', 'role:assign'),
    ('org_admin', 'library:manage'),
    ('org_admin', 'asset:capture'),
    ('org_admin', 'asset:upload'),
    ('org_admin', 'asset:delete'),
    ('org_admin', 'script:create'),
    ('org_admin', 'script:edit'),
    ('org_admin', 'script:view'),
    ('org_admin', 'review:submit'),
    ('org_admin', 'review:script'),
    ('org_admin', 'review:video'),
    ('org_admin', 'final:upload'),
    ('org_admin', 'publish:deploy'),
    ('org_admin', 'analytics:view'),
    ('org_admin', 'audit:view'),
    ('org_admin', 'ai:use'),
    ('org_admin', 'breakdown:annotate'),
    ('org_admin', 'system:settings');

-- ws_admin: 除 org:manage / workspace:create 外全部(20 项)
INSERT INTO role_permission (role, permission) VALUES
    ('ws_admin', 'workspace:manage'),
    ('ws_admin', 'member:manage'),
    ('ws_admin', 'role:assign'),
    ('ws_admin', 'library:manage'),
    ('ws_admin', 'asset:capture'),
    ('ws_admin', 'asset:upload'),
    ('ws_admin', 'asset:delete'),
    ('ws_admin', 'script:create'),
    ('ws_admin', 'script:edit'),
    ('ws_admin', 'script:view'),
    ('ws_admin', 'review:submit'),
    ('ws_admin', 'review:script'),
    ('ws_admin', 'review:video'),
    ('ws_admin', 'final:upload'),
    ('ws_admin', 'publish:deploy'),
    ('ws_admin', 'analytics:view'),
    ('ws_admin', 'audit:view'),
    ('ws_admin', 'ai:use'),
    ('ws_admin', 'breakdown:annotate'),
    ('ws_admin', 'system:settings');

-- reviewer: 8 项
INSERT INTO role_permission (role, permission) VALUES
    ('reviewer', 'asset:capture'),
    ('reviewer', 'asset:upload'),
    ('reviewer', 'script:view'),
    ('reviewer', 'review:script'),
    ('reviewer', 'review:video'),
    ('reviewer', 'analytics:view'),
    ('reviewer', 'ai:use'),
    ('reviewer', 'breakdown:annotate');

-- creator: 11 项(含 2 项 own-scoped)
INSERT INTO role_permission (role, permission) VALUES
    ('creator', 'asset:capture'),
    ('creator', 'asset:upload'),
    ('creator', 'asset:delete'),       -- 仅自己的,拦截器运行时校验
    ('creator', 'script:create'),
    ('creator', 'script:edit'),        -- 仅自己的
    ('creator', 'script:view'),
    ('creator', 'review:submit'),
    ('creator', 'final:upload'),
    ('creator', 'analytics:view'),
    ('creator', 'ai:use'),
    ('creator', 'breakdown:annotate');

-- editor: 3 项(script:view 只读由 service 层保障)
INSERT INTO role_permission (role, permission) VALUES
    ('editor', 'asset:upload'),
    ('editor', 'script:view'),
    ('editor', 'final:upload');

-- operator: 2 项
INSERT INTO role_permission (role, permission) VALUES
    ('operator', 'publish:deploy'),
    ('operator', 'analytics:view');
