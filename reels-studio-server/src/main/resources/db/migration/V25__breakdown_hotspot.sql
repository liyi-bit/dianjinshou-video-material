-- V25: 拉片工作台 · AI 爆点分析表 (P05 第一版)
-- 用户在拉片工作台点击"✨ AI 爆点分析"后,Qianwen VL 按视频内容返回若干个爆点片段,
-- 每个片段包含起止时间、五段式分析文本、标签、强度评分。

CREATE TABLE IF NOT EXISTS breakdown_hotspot_task (
    id                BIGSERIAL PRIMARY KEY,
    task_id           VARCHAR(32) NOT NULL UNIQUE,
    asset_id          BIGINT NOT NULL REFERENCES asset(id),
    org_id            BIGINT NOT NULL,
    workspace_id      BIGINT NOT NULL,
    status            VARCHAR(16) NOT NULL DEFAULT 'pending',
    progress          SMALLINT NOT NULL DEFAULT 0,
    progress_message  TEXT,
    error_message     TEXT,
    created_by        BIGINT,
    started_at        TIMESTAMPTZ,
    finished_at       TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_hotspot_task_asset ON breakdown_hotspot_task(asset_id);
CREATE INDEX IF NOT EXISTS idx_hotspot_task_tenant ON breakdown_hotspot_task(org_id, workspace_id);
COMMENT ON TABLE breakdown_hotspot_task IS '拉片 AI 爆点分析任务进度表';

CREATE TABLE IF NOT EXISTS breakdown_hotspot (
    id                BIGSERIAL PRIMARY KEY,
    hotspot_id        VARCHAR(32) NOT NULL UNIQUE,
    asset_id          BIGINT NOT NULL REFERENCES asset(id),
    org_id            BIGINT NOT NULL,
    workspace_id      BIGINT NOT NULL,

    -- 时间段(毫秒)
    start_ms          INTEGER NOT NULL,
    end_ms            INTEGER NOT NULL,

    -- 卡片头部
    title             VARCHAR(200),
    category          VARCHAR(32),

    -- 五段式正文(对照参考图 images/2.png)
    product_display   TEXT,
    key_elements      TEXT,
    content_strategy  TEXT,
    production_skill  TEXT,
    hotspot_relation  TEXT,

    -- 标签
    tags              TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],

    -- 评估
    score             SMALLINT,

    source            VARCHAR(16) NOT NULL DEFAULT 'ai',
    task_id           VARCHAR(32),
    created_by        BIGINT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_hotspot_asset ON breakdown_hotspot(asset_id, start_ms);
CREATE INDEX IF NOT EXISTS idx_hotspot_tenant ON breakdown_hotspot(org_id, workspace_id);
COMMENT ON TABLE breakdown_hotspot IS '拉片爆点标注 · 第一版仅支持 AI 生成';
