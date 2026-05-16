-- V39 · 素材下载次数统计
-- 每次前端下载成功后由 POST /api/v1/assets/{id}/download-count 原子递增
-- 默认 0,老数据自动回填,无需 backfill 脚本

ALTER TABLE asset ADD COLUMN download_count BIGINT NOT NULL DEFAULT 0;

COMMENT ON COLUMN asset.download_count IS '累计下载次数,前端 downloadManager fetch 成功后上报';
