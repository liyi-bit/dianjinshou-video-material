-- ============================================================
-- V11__settings_schema.sql
-- M1-Sprint4 TASK-M1-016 系统设置 · DDL
--
-- 来源:
--   - collab/api-contracts/settings.http(draft 契约)
--   - collab/plans/M1-Sprint4.md TASK-M1-016
--
-- 本迁移:
--   1. workspace 表加 settings JSONB 列(工作区设置子页数据)
--   2. 新建 storage_policy 表(存储策略子页)
--
-- 不做的事:
--   - 不动 AI 模型相关(M1-024 fe 只读卡片,BE 无端点)
--   - 不做 integration-webhook / audit-log / notification-rules / subscription
--     四个子页(推迟 M5 优化)
--   - storage_policy.type 约束只允许 'minio'(M2+ 再放开 cos/oss/s3)
-- ============================================================

-- 1) workspace 加 settings JSONB 列
ALTER TABLE workspace
    ADD COLUMN settings JSONB NOT NULL DEFAULT '{}'::jsonb;

COMMENT ON COLUMN workspace.settings IS 'M1-016 工作区设置(timezone/language/defaultAnalysisLevel/autoCleanup/features),结构见 settings.http';

-- 给已有 workspace 写入 M1 默认配置
UPDATE workspace
SET settings = jsonb_build_object(
    'timezone', 'Asia/Shanghai',
    'language', 'zh-CN',
    'defaultAnalysisLevel', 'P0',
    'autoCleanup', jsonb_build_object(
        'enabled', true,
        'retentionDays', 30
    ),
    'features', jsonb_build_object(
        'enableAiAnalysis', true,
        'enableUrlImport', true,
        'enableDirectoryWatch', false
    )
)
WHERE settings = '{}'::jsonb;


-- 2) storage_policy 表
CREATE TABLE storage_policy (
    id           BIGSERIAL PRIMARY KEY,
    org_id       BIGINT NOT NULL REFERENCES organization(id),
    workspace_id BIGINT REFERENCES workspace(id),       -- NULL = 组织级默认,非 NULL = workspace 级覆盖
    name         VARCHAR(100) NOT NULL,
    type         VARCHAR(20) NOT NULL,                   -- 'minio' | 'cos' | 'oss' | 's3'(M1 CHECK 只允许 minio)
    config       JSONB NOT NULL DEFAULT '{}'::jsonb,     -- { endpoint, bucket, region, accessKey? }
    is_default   BOOLEAN NOT NULL DEFAULT false,
    created_by   BIGINT REFERENCES user_account(id),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at   TIMESTAMPTZ,
    CONSTRAINT ck_storage_policy_type CHECK (type IN ('minio', 'cos', 'oss', 's3'))
);

-- M1 硬限制:只允许 minio(实装时 service 层再兜底,DB 约束只做枚举)
-- 注:CHECK 为何包含 cos/oss/s3 —— 为了 M2+ 放开时不用再改 schema

CREATE INDEX idx_storage_policy_org_ws ON storage_policy(org_id, workspace_id) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uk_storage_policy_default_per_scope
    ON storage_policy(org_id, COALESCE(workspace_id, 0))
    WHERE is_default = true AND deleted_at IS NULL;
-- 约束:每个 scope(org 或 org+ws)只能有一个 default

COMMENT ON TABLE storage_policy IS 'M1-016 存储策略子页 · M1 只支持 MinIO';
COMMENT ON COLUMN storage_policy.workspace_id IS 'NULL = 组织级默认,非 NULL = workspace 覆盖';
COMMENT ON COLUMN storage_policy.is_default IS '每个 scope 唯一 default(uk 约束)';

-- M1 种子数据:给每个现有 organization 插入一条 MinIO 默认策略
INSERT INTO storage_policy (org_id, workspace_id, name, type, config, is_default)
SELECT
    o.id,
    NULL,
    'MinIO 默认',
    'minio',
    jsonb_build_object(
        'endpoint', 'http://118.xxx.xxx.xxx:9000',
        'bucket', 'reels',
        'region', 'us-east-1'
    ),
    true
FROM organization o
WHERE NOT EXISTS (
    SELECT 1 FROM storage_policy sp
    WHERE sp.org_id = o.id AND sp.workspace_id IS NULL AND sp.is_default = true
);
