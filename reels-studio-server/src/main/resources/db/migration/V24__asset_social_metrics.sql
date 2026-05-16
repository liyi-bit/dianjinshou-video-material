-- ============================================================
-- V24 · 浏览器插件采集 · 社交指标 + 作者元数据(P3.7)
-- 注:V23 被并行的 M2 多引擎工作占用(ai_parse_task_engine.sql),本次社交指标顺延到 V24
--
-- 抖音 aweme/v1/web/aweme/detail 和小红书 api/sns/web/v1/feed 的响应里
-- 已经存在的字段(点赞 / 评论 / 收藏 / 分享 / 播放数 + 作者 + 发布时间),
-- 之前插件全部丢弃。这里补 9 列把数据落库。
--
-- 设计理由:
-- - count 用 BIGINT(爆款抖音可能上亿赞,INT 不够)
-- - count 默认 0(非 NULL),前端展示更干净
-- - author_id 加索引,后续做"该作者其它视频"查询用
-- ============================================================

ALTER TABLE asset
    ADD COLUMN IF NOT EXISTS like_count        BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS comment_count     BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS share_count       BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS favorite_count    BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS play_count        BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS author_name       VARCHAR(120),
    ADD COLUMN IF NOT EXISTS author_id         VARCHAR(120),
    ADD COLUMN IF NOT EXISTS author_avatar_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS published_at      TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_asset_author_id ON asset(author_id) WHERE author_id IS NOT NULL;

COMMENT ON COLUMN asset.like_count        IS '点赞数(douyin digg_count / xhs liked_count)';
COMMENT ON COLUMN asset.comment_count     IS '评论数';
COMMENT ON COLUMN asset.share_count       IS '分享数';
COMMENT ON COLUMN asset.favorite_count    IS '收藏数(douyin collect_count / xhs collected_count),前端 DTO 字段名 bookmarkCount';
COMMENT ON COLUMN asset.play_count        IS '播放数(部分平台 web 端不暴露,可能为 0)';
COMMENT ON COLUMN asset.author_name       IS '原作者昵称';
COMMENT ON COLUMN asset.author_id         IS '原作者唯一 ID(douyin sec_uid 或 uid / xhs user_id)';
COMMENT ON COLUMN asset.author_avatar_url IS '原作者头像 URL(原站 CDN)';
COMMENT ON COLUMN asset.published_at      IS '原始视频发布时间(douyin create_time / xhs time)';
