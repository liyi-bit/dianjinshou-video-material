-- V26: 拉片工作台 · 爆点评论子表 + 任务表加时间范围列
--
-- 1) breakdown_hotspot_task 增加 range_start_ms / range_end_ms 两列 —— 允许按选区发起 AI 分析
-- 2) 新增 breakdown_hotspot_comment —— 爆点卡片的讨论串,FK 级联删除

ALTER TABLE breakdown_hotspot_task
    ADD COLUMN IF NOT EXISTS range_start_ms INTEGER,
    ADD COLUMN IF NOT EXISTS range_end_ms   INTEGER;

COMMENT ON COLUMN breakdown_hotspot_task.range_start_ms IS '分析区间起点毫秒,NULL 表示全片';
COMMENT ON COLUMN breakdown_hotspot_task.range_end_ms   IS '分析区间终点毫秒,NULL 表示全片';

CREATE TABLE IF NOT EXISTS breakdown_hotspot_comment (
    id           BIGSERIAL PRIMARY KEY,
    comment_id   VARCHAR(32) NOT NULL UNIQUE,
    hotspot_id   VARCHAR(32) NOT NULL,
    asset_id     BIGINT NOT NULL REFERENCES asset(id),
    org_id       BIGINT NOT NULL,
    workspace_id BIGINT NOT NULL,
    parent_id    VARCHAR(32),
    content      TEXT NOT NULL,
    mentions     BIGINT[] NOT NULL DEFAULT ARRAY[]::BIGINT[],
    created_by   BIGINT NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_bhc_hotspot
        FOREIGN KEY (hotspot_id)
        REFERENCES breakdown_hotspot(hotspot_id)
        ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_bhc_hotspot ON breakdown_hotspot_comment(hotspot_id, created_at);
CREATE INDEX IF NOT EXISTS idx_bhc_asset   ON breakdown_hotspot_comment(asset_id);
CREATE INDEX IF NOT EXISTS idx_bhc_tenant  ON breakdown_hotspot_comment(org_id, workspace_id);

COMMENT ON TABLE breakdown_hotspot_comment IS '拉片爆点评论 · 支持团队讨论';
