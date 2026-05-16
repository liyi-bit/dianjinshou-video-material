-- ============================================================
-- V17__reviewer_seed.sql
-- TASK-M2-011 · reviewer 测试种子
--
-- 新增:
--   USR-00003  reviewer@reels.local / Reviewer@123456  (非超管, reviewer 角色)
--   加入 WS-00001(ORG-00001 的 WS1)以测试 I2: reviewer 无 final:upload → 403001
-- ============================================================

INSERT INTO user_account
    (user_id, email, password_hash, display_name, status, is_super_admin)
VALUES
    ('USR-00003',
     'reviewer@reels.local',
     crypt('Reviewer@123456', gen_salt('bf', 12)),
     '测试审核人',
     'active',
     FALSE);

INSERT INTO user_workspace_role
    (user_id, workspace_id, org_id, role)
VALUES
    ((SELECT id FROM user_account WHERE user_id = 'USR-00003'),
     (SELECT id FROM workspace    WHERE workspace_id = 'WS-00001'),
     (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
     'reviewer');
