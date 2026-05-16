-- V14 · M2-Sprint1 TASK-M2-001 脚本 schema
-- 表:script(主表) + script_version(版本快照)
-- 设计要点:
--   · shots 存 script.shots_json JSONB(A4 契约 shots 数组),TipTap 编辑器一次 save 全量覆盖
--   · script_version 只在「用户显式另存版本 / 提交审核」时写,autoSave=true 的 PUT 不写 version
--   · script.library_id NULLABLE(脚本可归属素材库也可工作区顶层;与 asset.library_id NOT NULL 不同)
--   · assetRefs(shots 内部)仅 JSON 存储,不建 FK · 反查「哪些脚本引用此素材」推迟到 M3+ 按需要建 side table

-- ------------------------------------------------------------
-- 1. script · 脚本主表
-- ------------------------------------------------------------
CREATE TABLE script (
    id               BIGSERIAL PRIMARY KEY,
    script_id        VARCHAR(30) NOT NULL UNIQUE,                -- SCR-YYYY-MM-NNNNN(app 层生成,同 asset_id pattern)
    org_id           BIGINT NOT NULL,
    workspace_id     BIGINT NOT NULL,
    library_id       BIGINT,                                     -- 脚本归属素材库(可 NULL = workspace 顶层)

    title            VARCHAR(500) NOT NULL,
    status           VARCHAR(20) NOT NULL DEFAULT 'draft',
    -- draft / pending_review / in_review / approved / conditional / rejected(改造 9 状态机)

    category         VARCHAR(50),                                -- 分类(UX-07 智能默认值复用)
    template_key     VARCHAR(50),                                -- 创建时选的模板 key(UX-07)
    current_version  VARCHAR(20) NOT NULL DEFAULT 'v1.0',        -- 当前版本号,用户可控

    shots_json       JSONB NOT NULL DEFAULT '[]'::jsonb,         -- 分镜数组(A4 契约 shots 字段)

    -- 冗余汇总字段(每次 save 由 app 层计算落表,列表页快速筛序)
    shot_count       INTEGER NOT NULL DEFAULT 0,
    word_count       INTEGER NOT NULL DEFAULT 0,
    total_duration   INTEGER NOT NULL DEFAULT 0,                 -- 秒

    is_deleted       BOOLEAN NOT NULL DEFAULT FALSE,
    created_by       BIGINT NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_script_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_script_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_script_library   FOREIGN KEY (library_id)   REFERENCES library(id),
    CONSTRAINT fk_script_creator   FOREIGN KEY (created_by)   REFERENCES user_account(id),
    CONSTRAINT ck_script_status    CHECK (status IN ('draft','pending_review','in_review','approved','conditional','rejected'))
);

CREATE INDEX idx_script_workspace     ON script(workspace_id)                 WHERE is_deleted = FALSE;
CREATE INDEX idx_script_org           ON script(org_id);
CREATE INDEX idx_script_library       ON script(library_id)                   WHERE library_id IS NOT NULL AND is_deleted = FALSE;
CREATE INDEX idx_script_status        ON script(workspace_id, status)         WHERE is_deleted = FALSE;
CREATE INDEX idx_script_creator       ON script(created_by, workspace_id)     WHERE is_deleted = FALSE;
CREATE INDEX idx_script_updated       ON script(workspace_id, updated_at DESC) WHERE is_deleted = FALSE;

COMMENT ON TABLE  script                 IS 'M2-001 脚本主表 · shots 以 JSONB 存于 shots_json 列';
COMMENT ON COLUMN script.script_id       IS '业务码 SCR-YYYY-MM-NNNNN,app 层 on-insert 生成';
COMMENT ON COLUMN script.shots_json      IS '分镜数组(A4 契约 shots) · 每次 PUT 全量覆盖';
COMMENT ON COLUMN script.status          IS '状态机:draft/pending_review/in_review/approved/conditional/rejected(改造 9)';
COMMENT ON COLUMN script.current_version IS '当前版本号(用户可控,格式 vN.M) · 显式另存版本或提交审核时 +1';
COMMENT ON COLUMN script.library_id      IS '归属素材库(可 NULL = workspace 顶层);与 asset.library_id NOT NULL 不同';
COMMENT ON COLUMN script.shot_count      IS '冗余:shots 数量,列表页快速显示';
COMMENT ON COLUMN script.word_count      IS '冗余:全部 voiceover + visual + notes 字数合计';
COMMENT ON COLUMN script.total_duration  IS '冗余:所有 shot.params.duration 求和(秒)';

-- ------------------------------------------------------------
-- 2. script_version · 脚本版本快照
-- ------------------------------------------------------------
CREATE TABLE script_version (
    id               BIGSERIAL PRIMARY KEY,
    script_ref_id    BIGINT NOT NULL,                            -- script.id(内部 FK)
    version          VARCHAR(20) NOT NULL,                       -- v1.0 / v2.0 ...

    title            VARCHAR(500) NOT NULL,                      -- 快照
    shots_json       JSONB NOT NULL,                             -- 快照
    shot_count       INTEGER NOT NULL DEFAULT 0,
    word_count       INTEGER NOT NULL DEFAULT 0,
    total_duration   INTEGER NOT NULL DEFAULT 0,

    source           VARCHAR(20) NOT NULL DEFAULT 'manual',      -- manual=用户显式另存 / submit=提交审核触发
    note             VARCHAR(500),                                -- 版本备注

    created_by       BIGINT NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_script_ver_script  FOREIGN KEY (script_ref_id) REFERENCES script(id) ON DELETE CASCADE,
    CONSTRAINT fk_script_ver_creator FOREIGN KEY (created_by)    REFERENCES user_account(id),
    CONSTRAINT uk_script_version     UNIQUE (script_ref_id, version),
    CONSTRAINT ck_script_ver_source  CHECK (source IN ('manual','submit'))
);

CREATE INDEX idx_script_ver_script ON script_version(script_ref_id, created_at DESC);

COMMENT ON TABLE  script_version         IS 'M2-001 脚本版本快照 · autoSave 的 PUT 不写 version · 用户显式另存 / 提交审核才写';
COMMENT ON COLUMN script_version.source  IS '来源:manual=用户显式另存 / submit=提交审核触发';
COMMENT ON COLUMN script_version.note    IS '版本备注(可选,用户输入)';
