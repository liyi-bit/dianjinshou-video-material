-- V16 · TASK-M2-011 成品管理 schema
-- 2 张表:finals 主表 + final_asset_usage 关联表(修订 8 素材引用)

-- --------------------------------------------------------
-- finals 主表
-- --------------------------------------------------------
CREATE TABLE finals (
    id                  BIGSERIAL PRIMARY KEY,
    final_id            VARCHAR(30)   NOT NULL UNIQUE,          -- FIN-YYYY-MM-XXXXX
    org_id              BIGINT        NOT NULL,
    workspace_id        BIGINT        NOT NULL,

    title               VARCHAR(500)  NOT NULL,
    description         TEXT,

    script_id           BIGINT,                                  -- nullable · 允许脱离脚本独立上传
    script_version      VARCHAR(20),                             -- 冗余提交时脚本版本快照

    video_asset_id      BIGINT        NOT NULL,                  -- FK asset(id · M1-008 video)
    cover_asset_id      BIGINT,                                  -- nullable · 封面图 asset
    duration_seconds    INTEGER,                                 -- 冗余 asset.duration · 列表显示

    status              VARCHAR(20)   NOT NULL DEFAULT 'draft',
    -- draft / pending_review / approved / rejected / published / archived

    current_review_id   BIGINT,                                  -- 最新 review · M2-007 target_type='final'
    published_at        TIMESTAMPTZ,                             -- 至少一个 publish_task 成功时记
    publish_count       INTEGER       NOT NULL DEFAULT 0,        -- 冗余:成功发布的 publish_task 数

    is_deleted          BOOLEAN       NOT NULL DEFAULT FALSE,
    created_by          BIGINT        NOT NULL,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_finals_org        FOREIGN KEY (org_id)          REFERENCES organization(id),
    CONSTRAINT fk_finals_workspace  FOREIGN KEY (workspace_id)    REFERENCES workspace(id),
    CONSTRAINT fk_finals_script     FOREIGN KEY (script_id)       REFERENCES script(id),
    CONSTRAINT fk_finals_video      FOREIGN KEY (video_asset_id)  REFERENCES asset(id),
    CONSTRAINT fk_finals_cover      FOREIGN KEY (cover_asset_id)  REFERENCES asset(id),
    CONSTRAINT fk_finals_creator    FOREIGN KEY (created_by)      REFERENCES user_account(id),
    CONSTRAINT ck_finals_status CHECK (status IN ('draft','pending_review','approved','rejected','published','archived'))
);

CREATE INDEX idx_finals_workspace ON finals(workspace_id)                WHERE is_deleted = FALSE;
CREATE INDEX idx_finals_status    ON finals(workspace_id, status)        WHERE is_deleted = FALSE;
CREATE INDEX idx_finals_script    ON finals(script_id)                   WHERE script_id IS NOT NULL AND is_deleted = FALSE;
CREATE INDEX idx_finals_creator   ON finals(workspace_id, created_by)   WHERE is_deleted = FALSE;
CREATE INDEX idx_finals_video     ON finals(video_asset_id);
CREATE INDEX idx_finals_published ON finals(workspace_id, published_at DESC) WHERE status = 'published' AND is_deleted = FALSE;

-- --------------------------------------------------------
-- final_asset_usage 关联表(修订 8)
-- --------------------------------------------------------
CREATE TABLE final_asset_usage (
    id          BIGSERIAL   PRIMARY KEY,
    final_id    BIGINT      NOT NULL,
    asset_id    BIGINT      NOT NULL,
    source      VARCHAR(20) NOT NULL DEFAULT 'script',          -- script / manual / auto
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_fau_final  FOREIGN KEY (final_id) REFERENCES finals(id) ON DELETE CASCADE,
    CONSTRAINT fk_fau_asset  FOREIGN KEY (asset_id) REFERENCES asset(id),
    CONSTRAINT uq_fau_pair   UNIQUE (final_id, asset_id),
    CONSTRAINT ck_fau_source CHECK (source IN ('script','manual','auto'))
);

CREATE INDEX idx_fau_asset ON final_asset_usage(asset_id);
