-- ============================================================
-- V3__test_tenant_seed.sql
-- TASK-M1-003 · 跨租户测试种子
--
-- 目的:为 RBAC + 租户隔离测试准备第二组数据,
--       使 curl 可以验证 "用户只能看到自己所在的工作区"。
--
-- 新增:
--   USR-00002  creator@reels.local / Creator@123456  (非超管)
--   ORG-00002  测试组织 B
--   WS-00002   测试工作区 B
--   USR-00002 → WS-00002 with role=creator
--
-- 注意:USR-00001(默认超管)不加入 WS-00002,
--       USR-00002 不加入 WS-00001,保证两人数据完全隔离。
-- ============================================================

INSERT INTO user_account
    (user_id, email, password_hash, display_name, status, is_super_admin)
VALUES
    ('USR-00002',
     'creator@reels.local',
     crypt('Creator@123456', gen_salt('bf', 12)),
     '测试编导',
     'active',
     FALSE);

INSERT INTO organization
    (org_id, name, industry, plan, max_members, max_storage_gb, owner_id)
VALUES
    ('ORG-00002',
     '测试组织 B',
     'default',
     'free',
     15,
     100,
     (SELECT id FROM user_account WHERE user_id = 'USR-00002'));

INSERT INTO workspace
    (workspace_id, org_id, name, description, created_by)
VALUES
    ('WS-00002',
     (SELECT id FROM organization WHERE org_id = 'ORG-00002'),
     '测试工作区 B',
     '仅供 TASK-M1-003 跨租户测试使用',
     (SELECT id FROM user_account WHERE user_id = 'USR-00002'));

INSERT INTO user_workspace_role
    (user_id, workspace_id, org_id, role)
VALUES
    ((SELECT id FROM user_account  WHERE user_id     = 'USR-00002'),
     (SELECT id FROM workspace     WHERE workspace_id = 'WS-00002'),
     (SELECT id FROM organization  WHERE org_id      = 'ORG-00002'),
     'creator');
