-- ============================================================
-- V10__ai_manual_trigger.sql
-- M1-Adjustments · TASK-M1-019 · 调整 4 · AI 上传后不再自动入队
--
-- 权威来源:
--   - collab/plans/M1-Adjustments.md TASK-M1-019
--   - docs/Reels-Studio-v3_5-最终版-开发计划书.md 调整 4(3158-3267 行)
--
-- 本迁移做三件事:
--   1. 扩展 asset.analysis_status 的 CHECK 枚举,加 'not_parsed'
--      (pending / analyzing / done / failed 继续兼容;done/failed 行不动)
--   2. 把默认值从 'pending' 改成 'not_parsed'
--   3. 把存量 'pending' 行 UPDATE 为 'not_parsed'(上传后默认不再进入自动 P1,
--      状态语义从"等 AI 调度"退回"未解析",等用户手动触发)
-- ============================================================

-- 1. 改 CHECK 枚举(先 DROP 旧约束,再加带 not_parsed 的新约束)
ALTER TABLE asset DROP CONSTRAINT IF EXISTS ck_asset_analysis_status;
ALTER TABLE asset
    ADD CONSTRAINT ck_asset_analysis_status
    CHECK (analysis_status IN ('not_parsed','pending','analyzing','done','failed'));

-- 2. 改默认值
ALTER TABLE asset
    ALTER COLUMN analysis_status SET DEFAULT 'not_parsed';

-- 3. 存量 pending → not_parsed(调整 4 反转:不再默认进 AI 队列)
UPDATE asset SET analysis_status = 'not_parsed' WHERE analysis_status = 'pending';

COMMENT ON COLUMN asset.analysis_status IS
    'D6 + 调整 4:AI 解析状态(not_parsed 默认/pending 旧兼容/analyzing/done/failed)。上传后默认 not_parsed,用户手动触发 POST /assets/{id}/ai-parse 才会进入 pending → analyzing → done/failed';
