-- V44 · 成片审核开始后允许 finals.status = in_review
-- ReviewService.start 会将 target_type='final' 的成片同步为 in_review，
-- V16 建表约束漏掉该状态，导致开始审核时触发 ck_finals_status 失败。

ALTER TABLE finals
    DROP CONSTRAINT IF EXISTS ck_finals_status;

ALTER TABLE finals
    ADD CONSTRAINT ck_finals_status
        CHECK (status IN ('draft','pending_review','in_review','approved','rejected','published','archived'));

COMMENT ON COLUMN finals.status IS '状态机:draft/pending_review/in_review/approved/rejected/published/archived';
