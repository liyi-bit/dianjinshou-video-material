-- V31 · 审核评分 · 任务 G(2026-04-14)
-- 原计划 V29,但 V29 被 asset_review_status_untagged 占用且已在 DB 中应用,
-- 本迁移顺延到 V31(V30 是 analysis_level 回填清洁)。
-- 成片审核 verdict 时审核人手填 1-5 星评分,落库到 review.score。
-- 脚本审核可不传(留 null)。

ALTER TABLE review ADD COLUMN score smallint;
ALTER TABLE review ADD CONSTRAINT review_score_range
    CHECK (score IS NULL OR (score BETWEEN 1 AND 5));
COMMENT ON COLUMN review.score IS '审核人手填 1-5 星评分,verdict 时填,可选;成片审核显示在右栏总评分卡';
