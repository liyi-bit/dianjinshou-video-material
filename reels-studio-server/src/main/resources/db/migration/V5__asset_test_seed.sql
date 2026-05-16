-- ============================================================
-- V5__asset_test_seed.sql
-- TASK-M1-007 · 素材库 CRUD + 素材列表 API 的测试种子
--
-- 说明:
--   给 WS-00001(超管默认工作区)预置最小可演示数据:
--     - 1 个 library  "默认素材库"
--     - 2 个 folder   "案例视频" / "案例视频/2026-Q1"
--     - 3 个 asset    覆盖不同 rating / analysisStatus / tags
--   这样 M1-007 的 GET /libraries / folders/tree / assets 有可验证输出,
--   且 M1-007 CRUD 可以在它之外再创建新 library 验证写路径。
--
--   属于「test fixtures in migration」模式,与 V3__test_tenant_seed.sql
--   同模式;生产上线前清理或加 profile 过滤。
-- ============================================================

-- 1. 1 个 library 在 WS-00001
INSERT INTO library (library_id, org_id, workspace_id, name, description, access_type, created_by)
SELECT 'LIB-SEED0001',
       (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
       (SELECT id FROM workspace   WHERE workspace_id = 'WS-00001'),
       '默认素材库',
       'M1-Sprint2 测试种子(改造 8 演示)',
       'team',
       (SELECT id FROM user_account WHERE user_id = 'USR-00001');

-- 2. 2 个 folder
INSERT INTO folder (folder_id, org_id, workspace_id, library_id, parent_id, name, path, sort_order, created_by)
SELECT 'FD-SEED0001',
       (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
       (SELECT id FROM workspace   WHERE workspace_id = 'WS-00001'),
       (SELECT id FROM library     WHERE library_id = 'LIB-SEED0001'),
       NULL,
       '案例视频',
       '/案例视频',
       0,
       (SELECT id FROM user_account WHERE user_id = 'USR-00001');

INSERT INTO folder (folder_id, org_id, workspace_id, library_id, parent_id, name, path, sort_order, created_by)
SELECT 'FD-SEED0002',
       (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
       (SELECT id FROM workspace   WHERE workspace_id = 'WS-00001'),
       (SELECT id FROM library     WHERE library_id = 'LIB-SEED0001'),
       (SELECT id FROM folder      WHERE folder_id  = 'FD-SEED0001'),
       '2026-Q1',
       '/案例视频/2026-Q1',
       0,
       (SELECT id FROM user_account WHERE user_id = 'USR-00001');

-- 3. 3 个 asset(不同 rating / analysis_status / tags 覆盖)
INSERT INTO asset (
    asset_id, org_id, workspace_id, library_id, folder_id,
    title, description, file_name, file_size, format, duration,
    width, height, resolution, thumbnail_url, rating, tags,
    analysis_status, review_status, source_type, source_url, created_by
)
SELECT 'AST-2026-04-00001',
       (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
       (SELECT id FROM workspace   WHERE workspace_id = 'WS-00001'),
       (SELECT id FROM library     WHERE library_id = 'LIB-SEED0001'),
       (SELECT id FROM folder      WHERE folder_id  = 'FD-SEED0001'),
       '退休带老伴避寒养老',
       '退休带老伴避寒养老... #云南养老',
       'video_01.mp4',
       63300000,
       'mp4',
       103,
       1080, 1920, '1080x1920',
       'https://cdn.reels.local/thumbs/1.jpg',
       4.8,
       ARRAY['云南养老','避寒','退休']::TEXT[],
       'done',
       'analyzed',
       'plugin',
       'https://v.douyin.com/example1',
       (SELECT id FROM user_account WHERE user_id = 'USR-00001');

INSERT INTO asset (
    asset_id, org_id, workspace_id, library_id, folder_id,
    title, description, file_name, file_size, format, duration,
    width, height, resolution, thumbnail_url, rating, tags,
    analysis_status, review_status, source_type, created_by
)
SELECT 'AST-2026-04-00002',
       (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
       (SELECT id FROM workspace   WHERE workspace_id = 'WS-00001'),
       (SELECT id FROM library     WHERE library_id = 'LIB-SEED0001'),
       (SELECT id FROM folder      WHERE folder_id  = 'FD-SEED0002'),
       '春节返乡拍摄花絮',
       'Q1 备选素材,未拉片',
       'video_02.mp4',
       128500000,
       'mp4',
       215,
       1920, 1080, '1920x1080',
       NULL,
       3.5,
       ARRAY['花絮','春节']::TEXT[],
       'analyzing',
       'not_analyzed',
       'upload',
       (SELECT id FROM user_account WHERE user_id = 'USR-00001');

INSERT INTO asset (
    asset_id, org_id, workspace_id, library_id, folder_id,
    title, description, file_name, file_size, format, duration,
    width, height, resolution, thumbnail_url, rating, tags,
    analysis_status, review_status, source_type, created_by
)
SELECT 'AST-2026-04-00003',
       (SELECT id FROM organization WHERE org_id = 'ORG-00001'),
       (SELECT id FROM workspace   WHERE workspace_id = 'WS-00001'),
       (SELECT id FROM library     WHERE library_id = 'LIB-SEED0001'),
       NULL,  -- 根目录下,无 folder
       '竞品分析 · 同质化示例',
       '根目录素材,无文件夹归属',
       'video_03.mp4',
       45600000,
       'mp4',
       87,
       1080, 1920, '1080x1920',
       'https://cdn.reels.local/thumbs/3.jpg',
       4.2,
       ARRAY['竞品','爆点']::TEXT[],
       'done',
       'highlight',
       'upload',
       (SELECT id FROM user_account WHERE user_id = 'USR-00001');
