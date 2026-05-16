-- ============================================================
-- V6__ai_schema.sql
-- M1-Sprint3 · AI 三级分析管线基建(F3 调整 2)
--
-- 字段定义源:
--   - 计划书「调整 2 · AI 三级分析策略」(3042-3141 行)
--   - be→arch handoff: 2026-04-10-be-to-arch-m1-sprint3-prep.md §2.4
--
-- 本迁移产出:
--   1. ai_analysis_result   AI 分析结果(P0/P1/P2 多级 + cost_meta 审计)
--   2. system_config        workspace 级配置(默认分析级别等)
--   3. asset.srt_content    Whisper 转写最新结果(列表/详情侧用)
--   4. asset.analysis_level 当前已完成到哪一级(P0/P1/P2,NULL=未开始)
--
-- 设计要点:
--   - D6:字段统一用 analysis_*,禁止 analyze_*
--   - F1:所有业务表带 org_id + workspace_id 双字段,
--         匹配 TenantSqlRewriter / TenantSqlInterceptor
--   - 不动 asset.analysis_status 枚举(向前兼容 M1-007/008 curl 基线)
--     新增 analysis_level 列表达多级进度;前端组合判断:
--     analysis_status='done' && analysis_level='P1' → 「P1 已完成」+ 「升级 P2」
--   - whisper_srt 在 ai_analysis_result 是审计快照;asset.srt_content
--     是「最新一次成功的 Whisper 转写」,便于列表侧直接读
--   - 不引入 pgvector(D2 决策:M1 先 stub,M3 再上语义搜索)
-- ============================================================

-- ------------------------------------------------------------
-- 1. ai_analysis_result · AI 分析结果(P0/P1/P2 多级)
-- ------------------------------------------------------------
CREATE TABLE ai_analysis_result (
    id                BIGSERIAL PRIMARY KEY,
    asset_id          BIGINT      NOT NULL,
    org_id            BIGINT      NOT NULL,
    workspace_id      BIGINT      NOT NULL,

    level             VARCHAR(4)  NOT NULL,            -- P0 / P1 / P2

    -- P0 产物(FFprobe + 缩略图 + pHash)
    ffprobe_meta      JSONB,                           -- {duration,width,height,bitrate,format,codec,...}
    thumbnail_url     VARCHAR(1000),
    keyframe_urls     TEXT[],                          -- 5 关键帧(P2 用)
    phash             VARCHAR(64),

    -- P1 产物(Whisper)
    whisper_srt       TEXT,                            -- 完整 SRT 字幕
    whisper_segments  JSONB,                           -- [{start,end,text}]

    -- P2 产物(通义千问 VL 画面理解)
    vision_tags       TEXT[],
    vision_summary    TEXT,
    vision_raw        JSONB,                           -- 模型原始返回(便于审计/重解析)

    -- 成本审计(M4 看板用)
    cost_meta         JSONB,                           -- {tokens, latency_ms, api_cost_cny, model}

    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_aar_asset     FOREIGN KEY (asset_id)     REFERENCES asset(id) ON DELETE CASCADE,
    CONSTRAINT fk_aar_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_aar_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT ck_aar_level     CHECK (level IN ('P0','P1','P2'))
);

CREATE INDEX idx_aar_asset_level ON ai_analysis_result(asset_id, level);
CREATE INDEX idx_aar_workspace   ON ai_analysis_result(workspace_id);
CREATE INDEX idx_aar_org         ON ai_analysis_result(org_id);
CREATE INDEX idx_aar_created_at  ON ai_analysis_result(created_at DESC);

COMMENT ON TABLE  ai_analysis_result          IS 'F3 调整 2:AI 三级分析结果(P0/P1/P2),每次运行写一行,asset 历次运行可审计';
COMMENT ON COLUMN ai_analysis_result.level    IS 'P0 快速(FFprobe+缩略图+pHash) / P1 标准(+Whisper+Embedding) / P2 深度(+通义千问 VL)';
COMMENT ON COLUMN ai_analysis_result.cost_meta IS '成本审计:{tokens, latency_ms, api_cost_cny, model},M4 看板汇总';

-- ------------------------------------------------------------
-- 2. system_config · workspace 级配置
-- (M1-Sprint3 首用:default-analysis-level;后续 workspace 级别开关都走这)
-- ------------------------------------------------------------
CREATE TABLE system_config (
    id            BIGSERIAL PRIMARY KEY,
    org_id        BIGINT       NOT NULL,
    workspace_id  BIGINT       NOT NULL,
    config_key    VARCHAR(100) NOT NULL,
    config_value  TEXT,
    updated_by    BIGINT,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_syscfg_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_syscfg_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT uq_syscfg_ws_key    UNIQUE (workspace_id, config_key)
);

CREATE INDEX idx_syscfg_org       ON system_config(org_id);
CREATE INDEX idx_syscfg_workspace ON system_config(workspace_id);

COMMENT ON TABLE  system_config            IS 'workspace 级配置 KV(M1-Sprint3 首用:default-analysis-level)';
COMMENT ON COLUMN system_config.config_key IS '已知 key:default-analysis-level(P0|P1|P2,默认 P1)';

-- ------------------------------------------------------------
-- 3. asset 表追加两列
-- ------------------------------------------------------------
ALTER TABLE asset
    ADD COLUMN srt_content    TEXT,
    ADD COLUMN analysis_level VARCHAR(4);

ALTER TABLE asset
    ADD CONSTRAINT ck_asset_analysis_level
    CHECK (analysis_level IS NULL OR analysis_level IN ('P0','P1','P2'));

CREATE INDEX idx_asset_analysis_level ON asset(analysis_level) WHERE analysis_level IS NOT NULL;

COMMENT ON COLUMN asset.srt_content    IS 'Whisper 最新一次成功的 SRT 转写(P1 完成后写入,列表/详情直接读)';
COMMENT ON COLUMN asset.analysis_level IS 'F3 调整 2:当前已完成到哪一级(NULL=未开始 / P0 / P1 / P2),与 analysis_status 组合判断';
