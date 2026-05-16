-- V29 · 素材库快捷筛选四状态互斥改造
--
-- 背景:
--   截图里侧栏快捷筛选("待拉片/已拉片/未标签/爆点")之前是三个字段混合判定:
--     - 待拉片/已拉片/爆点 来自 asset.review_status
--     - 未标签           来自 asset.tags = '{}' 的派生条件
--   导致一条素材可能同时是"待拉片 + 未标签",语义不互斥。
--
-- 本迁移把四个状态收敛到 review_status 单列:
--   1) 新增枚举值 'untagged'(未标签),扩 CHECK 约束。
--   2) 列默认值从 'not_analyzed' 改为 'untagged' —— 新上传素材默认进"未标签"桶。
--   3) 回填:历史行中 tags 为空数组且 review_status = 'not_analyzed' 的,
--      认为等同"未标签",更新为 'untagged'。已经有用户标签 / 已经被拉过片 /
--      已经被标为爆点的行一律保持原值。

ALTER TABLE asset DROP CONSTRAINT IF EXISTS ck_asset_review_status;

ALTER TABLE asset
    ADD CONSTRAINT ck_asset_review_status
    CHECK (review_status IN ('untagged','not_analyzed','analyzing','analyzed','highlight'));

ALTER TABLE asset ALTER COLUMN review_status SET DEFAULT 'untagged';

UPDATE asset
   SET review_status = 'untagged',
       updated_at    = NOW()
 WHERE review_status = 'not_analyzed'
   AND (tags IS NULL OR array_length(tags, 1) IS NULL);

COMMENT ON COLUMN asset.review_status IS
    'D6:人工拉片/标注状态(untagged/not_analyzed/analyzing/analyzed/highlight) · V29 四状态互斥';
