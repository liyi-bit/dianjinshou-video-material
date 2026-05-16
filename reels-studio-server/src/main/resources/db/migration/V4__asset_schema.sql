-- ============================================================
-- V4__asset_schema.sql
-- TASK-M1-006 · 素材库 / 文件夹 / 素材 相关 8 张表
--
-- 字段定义源:
--   - 改造 8 · 素材库三层架构(计划书 1813-1925 行,library DDL 逐字段对齐)
--   - 补齐 C · ER 关联图(计划书 2842-2890 行,外键清单)
--   - 补齐 A2/A3 · 上传/列表契约(计划书 2472-2554 行,asset 字段)
--   - F3 调整 2 · AI 分析三级策略(ai_parse_task.level 支持 P0/P1/P2)
--
-- 8 张表:
--   1. library              素材库(改造 8 新增层)
--   2. folder               文件夹(树形 + 物化路径)
--   3. asset                素材主表
--   4. asset_folder_rels    素材↔文件夹 多对多
--   5. asset_phashes        感知哈希(M3 用)
--   6. tag_library          标签库(标签池,per workspace)
--   7. tag_preset           预设标签(属于某个 tag_library)
--   8. ai_parse_task        AI 分析任务(M1-Sprint3 用)
--
-- 关键约束:
--   - D6:AI 自动分析状态字段统一叫 analysis_status,人工拉片
--         状态叫 review_status。禁止 analyze_status(即使新 docs
--         A3 JSON 写了 analyzeStatus,D6 优先级更高)。
--   - F1 调整 1:所有业务表继续加 org_id,保持和
--         MyBatis TenantSqlRewriter / TenantSqlInterceptor 一致。
--         rewriter 要求 {table}.org_id + {table}.workspace_id 双字段存在。
--   - F2 改造 8:library 是 folder/asset 之上的一层,folder 和
--         asset 都必须有 library_id 外键。
--   - 软删:所有业务表用 is_deleted 软删,不物理删除
--         (level 级联软删在 service 层处理)。
--   - team_group_id:改造 8 要求归属小组,但 team_group 表要到
--         M1-Sprint4 团队管理才建。本次先留 BIGINT NULL + 索引,
--         不加 FK,M1-Sprint4 时 ALTER 补外键。
-- ============================================================

-- ------------------------------------------------------------
-- 1. library · 素材库(F2 改造 8 新增层)
-- 源:计划书 1905-1918 行 + F1 保留 org_id + 软删
-- ------------------------------------------------------------
CREATE TABLE library (
    id              BIGSERIAL PRIMARY KEY,
    library_id      VARCHAR(20) NOT NULL UNIQUE,           -- LIB-XXXXX
    org_id          BIGINT NOT NULL,
    workspace_id    BIGINT NOT NULL,
    name            VARCHAR(200) NOT NULL,
    description     TEXT,
    team_group_id   BIGINT,                                 -- 归属团队小组,M1-Sprint4 补 FK
    access_type     VARCHAR(20) NOT NULL DEFAULT 'team',    -- team/group/private
    created_by      BIGINT NOT NULL,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_library_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_library_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_library_creator   FOREIGN KEY (created_by)   REFERENCES user_account(id),
    CONSTRAINT ck_library_access CHECK (access_type IN ('team','group','private'))
);

CREATE INDEX idx_library_workspace ON library(workspace_id) WHERE is_deleted = FALSE;
CREATE INDEX idx_library_org       ON library(org_id);
CREATE INDEX idx_library_team_grp  ON library(team_group_id) WHERE team_group_id IS NOT NULL;
CREATE INDEX idx_library_creator   ON library(created_by);

COMMENT ON TABLE  library                 IS '素材库(改造 8 新增层,workspace → library → folder → asset)';
COMMENT ON COLUMN library.library_id      IS '业务编码 LIB-XXXXX';
COMMENT ON COLUMN library.access_type     IS 'team=工作区全员可见 / group=小组可见 / private=仅创建者';
COMMENT ON COLUMN library.team_group_id   IS '归属小组 id(M1-Sprint4 team_group 建表后补 FK)';

-- ------------------------------------------------------------
-- 2. folder · 文件夹(树形,per library,含物化路径)
-- ------------------------------------------------------------
CREATE TABLE folder (
    id              BIGSERIAL PRIMARY KEY,
    folder_id       VARCHAR(20) NOT NULL UNIQUE,            -- FD-XXXXX
    org_id          BIGINT NOT NULL,
    workspace_id    BIGINT NOT NULL,
    library_id      BIGINT NOT NULL,
    parent_id       BIGINT,                                  -- 自引用,NULL = 顶层
    name            VARCHAR(200) NOT NULL,
    path            VARCHAR(1000) NOT NULL DEFAULT '/',      -- 物化路径 /a/b/c
    sort_order      INTEGER NOT NULL DEFAULT 0,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_by      BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_folder_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_folder_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_folder_library   FOREIGN KEY (library_id)   REFERENCES library(id),
    CONSTRAINT fk_folder_parent    FOREIGN KEY (parent_id)    REFERENCES folder(id),
    CONSTRAINT fk_folder_creator   FOREIGN KEY (created_by)   REFERENCES user_account(id)
);

CREATE INDEX idx_folder_library   ON folder(library_id) WHERE is_deleted = FALSE;
CREATE INDEX idx_folder_parent    ON folder(parent_id)  WHERE parent_id IS NOT NULL;
CREATE INDEX idx_folder_workspace ON folder(workspace_id);
CREATE INDEX idx_folder_org       ON folder(org_id);
CREATE INDEX idx_folder_path      ON folder(library_id, path);

COMMENT ON TABLE  folder          IS '文件夹(树形 + 物化路径,挂在 library 下)';
COMMENT ON COLUMN folder.path     IS '物化路径,如 /案例视频/2026-Q1,加速祖先/子孙查询';
COMMENT ON COLUMN folder.parent_id IS '父文件夹,NULL = library 直接子节点';

-- ------------------------------------------------------------
-- 3. asset · 素材主表
-- 字段对齐补齐 A3 响应 + 上传流程 + D6 字段命名陷阱
-- ------------------------------------------------------------
CREATE TABLE asset (
    id                BIGSERIAL PRIMARY KEY,
    asset_id          VARCHAR(30) NOT NULL UNIQUE,          -- AST-YYYY-MM-NNNNN
    org_id            BIGINT NOT NULL,
    workspace_id      BIGINT NOT NULL,
    library_id        BIGINT NOT NULL,
    folder_id         BIGINT,                                -- 主文件夹(可 NULL = 根),多文件夹走 asset_folder_rels

    title             VARCHAR(500) NOT NULL,
    description       TEXT,
    notes             TEXT,                                   -- 人工备注(详情面板)

    file_name         VARCHAR(500) NOT NULL,
    file_md5          VARCHAR(64),
    file_size         BIGINT NOT NULL DEFAULT 0,              -- 字节
    format            VARCHAR(20),                            -- mp4/mov/mkv...
    duration          INTEGER,                                -- 秒
    width             INTEGER,
    height            INTEGER,
    resolution        VARCHAR(20),                            -- 冗余 "1080x1920",方便前端直接显示
    storage_url       VARCHAR(1000),                          -- 对象存储路径
    thumbnail_url     VARCHAR(1000),

    rating            NUMERIC(3,1) NOT NULL DEFAULT 0,        -- 0.0 - 5.0
    tags              TEXT[] NOT NULL DEFAULT '{}',           -- 轻量级 tag 数组,managed tag 走 tag_preset

    -- D6:AI 自动分析 vs 人工拉片,两个独立状态字段
    analysis_status   VARCHAR(20) NOT NULL DEFAULT 'pending', -- pending/analyzing/done/failed
    review_status     VARCHAR(20) NOT NULL DEFAULT 'not_analyzed', -- not_analyzed/analyzing/analyzed/highlight

    source_type       VARCHAR(20) NOT NULL DEFAULT 'upload',  -- upload/plugin/url/watch_dir
    source_url        VARCHAR(1000),

    is_deleted        BOOLEAN NOT NULL DEFAULT FALSE,
    created_by        BIGINT NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_asset_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_asset_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_asset_library   FOREIGN KEY (library_id)   REFERENCES library(id),
    CONSTRAINT fk_asset_folder    FOREIGN KEY (folder_id)    REFERENCES folder(id),
    CONSTRAINT fk_asset_creator   FOREIGN KEY (created_by)   REFERENCES user_account(id),
    CONSTRAINT ck_asset_analysis_status CHECK (analysis_status IN ('pending','analyzing','done','failed')),
    CONSTRAINT ck_asset_review_status   CHECK (review_status   IN ('not_analyzed','analyzing','analyzed','highlight')),
    CONSTRAINT ck_asset_source_type     CHECK (source_type    IN ('upload','plugin','url','watch_dir')),
    CONSTRAINT ck_asset_rating          CHECK (rating >= 0 AND rating <= 5)
);

CREATE INDEX idx_asset_library         ON asset(library_id)          WHERE is_deleted = FALSE;
CREATE INDEX idx_asset_folder          ON asset(folder_id)           WHERE folder_id IS NOT NULL AND is_deleted = FALSE;
CREATE INDEX idx_asset_workspace       ON asset(workspace_id);
CREATE INDEX idx_asset_org             ON asset(org_id);
CREATE INDEX idx_asset_analysis_status ON asset(analysis_status);
CREATE INDEX idx_asset_review_status   ON asset(review_status);
CREATE INDEX idx_asset_created_at      ON asset(library_id, created_at DESC);
CREATE INDEX idx_asset_md5             ON asset(file_md5)            WHERE file_md5 IS NOT NULL;
CREATE INDEX idx_asset_tags            ON asset USING GIN (tags);

COMMENT ON TABLE  asset                 IS '素材主表(workspace → library → folder 下)';
COMMENT ON COLUMN asset.analysis_status IS 'D6:AI 自动分析状态(pending/analyzing/done/failed)。禁止与 review_status 混用';
COMMENT ON COLUMN asset.review_status   IS 'D6:人工拉片状态(not_analyzed/analyzing/analyzed/highlight)';
COMMENT ON COLUMN asset.source_type     IS '来源:upload=分片上传 / plugin=浏览器插件 / url=URL 导入(A1 兜底) / watch_dir=监控目录';

-- ------------------------------------------------------------
-- 4. asset_folder_rels · 素材 ↔ 文件夹 多对多
-- (一个素材可以被放到多个文件夹,asset.folder_id 只是「主」文件夹)
-- ------------------------------------------------------------
CREATE TABLE asset_folder_rels (
    asset_id     BIGINT NOT NULL,
    folder_id    BIGINT NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (asset_id, folder_id),
    CONSTRAINT fk_afr_asset  FOREIGN KEY (asset_id)  REFERENCES asset(id)  ON DELETE CASCADE,
    CONSTRAINT fk_afr_folder FOREIGN KEY (folder_id) REFERENCES folder(id) ON DELETE CASCADE
);

CREATE INDEX idx_afr_folder ON asset_folder_rels(folder_id);

COMMENT ON TABLE asset_folder_rels IS '素材-文件夹 多对多关联(asset.folder_id 为主文件夹)';

-- ------------------------------------------------------------
-- 5. asset_phashes · 感知哈希(M3 去重/同质化预警用)
-- ------------------------------------------------------------
CREATE TABLE asset_phashes (
    id           BIGSERIAL PRIMARY KEY,
    asset_id     BIGINT NOT NULL,
    frame_index  INTEGER NOT NULL DEFAULT 0,        -- 第几关键帧
    phash        VARCHAR(64) NOT NULL,               -- 64-bit pHash 十六进制
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_phash_asset FOREIGN KEY (asset_id) REFERENCES asset(id) ON DELETE CASCADE,
    CONSTRAINT uq_phash_asset_frame UNIQUE (asset_id, frame_index)
);

CREATE INDEX idx_phash_asset ON asset_phashes(asset_id);
CREATE INDEX idx_phash_value ON asset_phashes(phash);

COMMENT ON TABLE asset_phashes IS '素材感知哈希(M3 同质化预警,pHash 64bit)';

-- ------------------------------------------------------------
-- 6. tag_library · 标签库(标签池,每个 workspace 一组)
-- ------------------------------------------------------------
CREATE TABLE tag_library (
    id              BIGSERIAL PRIMARY KEY,
    org_id          BIGINT NOT NULL,
    workspace_id    BIGINT NOT NULL,
    name            VARCHAR(100) NOT NULL,                  -- 标签库名(如「医美标签库」)
    description     TEXT,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_by      BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_tagl_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_tagl_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_tagl_creator   FOREIGN KEY (created_by)   REFERENCES user_account(id),
    CONSTRAINT uq_tagl_workspace_name UNIQUE (workspace_id, name)
);

CREATE INDEX idx_tagl_workspace ON tag_library(workspace_id) WHERE is_deleted = FALSE;
CREATE INDEX idx_tagl_org       ON tag_library(org_id);

COMMENT ON TABLE tag_library IS '标签库(每个 workspace 下的标签池,tag_preset 挂在它下面)';

-- ------------------------------------------------------------
-- 7. tag_preset · 预设标签(属于某个 tag_library)
-- 源:补齐 C ER「tag_library (1) ──< (N) tag_preset」
-- ------------------------------------------------------------
CREATE TABLE tag_preset (
    id              BIGSERIAL PRIMARY KEY,
    tag_library_id  BIGINT NOT NULL,
    org_id          BIGINT NOT NULL,
    workspace_id    BIGINT NOT NULL,
    name            VARCHAR(100) NOT NULL,                  -- 标签文字,如「云南养老」
    category        VARCHAR(50),                             -- 分类(地域/人群/场景...)
    color           VARCHAR(20),                             -- #RRGGBB
    sort_order      INTEGER NOT NULL DEFAULT 0,
    usage_count     INTEGER NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_tagp_library   FOREIGN KEY (tag_library_id) REFERENCES tag_library(id) ON DELETE CASCADE,
    CONSTRAINT fk_tagp_org       FOREIGN KEY (org_id)         REFERENCES organization(id),
    CONSTRAINT fk_tagp_workspace FOREIGN KEY (workspace_id)   REFERENCES workspace(id),
    CONSTRAINT uq_tagp_library_name UNIQUE (tag_library_id, name)
);

CREATE INDEX idx_tagp_library   ON tag_preset(tag_library_id);
CREATE INDEX idx_tagp_workspace ON tag_preset(workspace_id);
CREATE INDEX idx_tagp_category  ON tag_preset(workspace_id, category) WHERE category IS NOT NULL;

COMMENT ON TABLE tag_preset IS '预设标签(挂在 tag_library 下,asset.tags 可引用其 name)';

-- ------------------------------------------------------------
-- 8. ai_parse_task · AI 分析任务(M1-Sprint3 用)
-- F3 调整 2:支持 P0/P1/P2 三级策略
-- ------------------------------------------------------------
CREATE TABLE ai_parse_task (
    id              BIGSERIAL PRIMARY KEY,
    task_id         VARCHAR(30) NOT NULL UNIQUE,             -- AI-TASK-NNNNN
    org_id          BIGINT NOT NULL,
    workspace_id    BIGINT NOT NULL,
    asset_id        BIGINT NOT NULL,
    level           VARCHAR(4) NOT NULL DEFAULT 'P1',        -- P0/P1/P2 (F3 调整 2)
    status          VARCHAR(20) NOT NULL DEFAULT 'pending',  -- pending/running/completed/failed/cancelled
    priority        INTEGER NOT NULL DEFAULT 5,              -- 0 最高,9 最低(对应 redis ai:queue:p0~p3)
    error_message   TEXT,
    result_summary  TEXT,                                     -- 成功时写入摘要指针
    started_at      TIMESTAMPTZ,
    finished_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_aipt_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_aipt_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_aipt_asset     FOREIGN KEY (asset_id)     REFERENCES asset(id) ON DELETE CASCADE,
    CONSTRAINT ck_aipt_level  CHECK (level  IN ('P0','P1','P2')),
    CONSTRAINT ck_aipt_status CHECK (status IN ('pending','running','completed','failed','cancelled'))
);

CREATE INDEX idx_aipt_asset      ON ai_parse_task(asset_id);
CREATE INDEX idx_aipt_status     ON ai_parse_task(status, priority) WHERE status IN ('pending','running');
CREATE INDEX idx_aipt_workspace  ON ai_parse_task(workspace_id);
CREATE INDEX idx_aipt_created    ON ai_parse_task(created_at DESC);

COMMENT ON TABLE  ai_parse_task       IS 'AI 分析任务队列(M1-Sprint3 启用,支持 P0/P1/P2 三级)';
COMMENT ON COLUMN ai_parse_task.level IS 'F3 调整 2:P0 快速(FFprobe+缩略图+pHash) / P1 标准(+Whisper+Embedding) / P2 深度(+通义千问 VL)';
