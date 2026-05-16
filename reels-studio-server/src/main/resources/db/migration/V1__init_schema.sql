-- ============================================================
-- V1__init_schema.sql
-- TASK-M1-001 · 数据库初始化
--
-- 5 张表:organization / workspace / user_account /
--         user_workspace_role / role_permission
--
-- 字段定义源:
--   - 计划书 2213-2224 行(organization)
--   - 计划书 2236-2245 行(workspace)
--   - 计划书 2340-2359 行(user_workspace_role + role_permission)
--   - user_account 无完整 DDL,按任务拆分第 167 行提示
--     (邮箱/手机/密码哈希/头像/状态)设计
--
-- 主键策略:BIGSERIAL(与计划书全文一致,未采用 sprint 文件
--   gen_random_uuid() 建议,理由:后续 breakdown_annotation/
--   library 等表均为 BIGSERIAL,混用会导致 FK 类型不匹配)
-- pgvector:本次不 CREATE EXTENSION vector,延后到远程 PG 装好
--   vector.so 后由独立迁移加入(M3 前必做)
-- ============================================================

-- pgcrypto 用于 V2 种子数据的 BCrypt 密码加密
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ------------------------------------------------------------
-- user_account · 用户账号(跨组织,通过 user_workspace_role 关联)
-- ------------------------------------------------------------
CREATE TABLE user_account (
    id              BIGSERIAL PRIMARY KEY,
    user_id         VARCHAR(20) NOT NULL UNIQUE,          -- USR-XXXXX 业务编码
    email           VARCHAR(200) NOT NULL UNIQUE,
    phone           VARCHAR(20) UNIQUE,
    password_hash   VARCHAR(100) NOT NULL,                -- BCrypt(12 rounds) ~ 60 字符
    display_name    VARCHAR(100) NOT NULL,
    avatar_url      VARCHAR(500),
    status          VARCHAR(20) NOT NULL DEFAULT 'active', -- active/disabled/pending
    is_super_admin  BOOLEAN NOT NULL DEFAULT FALSE,
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_user_account_email  ON user_account(email);
CREATE INDEX idx_user_account_phone  ON user_account(phone) WHERE phone IS NOT NULL;
CREATE INDEX idx_user_account_status ON user_account(status);

COMMENT ON TABLE  user_account                 IS '用户账号(全局唯一,跨组织)';
COMMENT ON COLUMN user_account.user_id         IS '业务编码 USR-XXXXX';
COMMENT ON COLUMN user_account.password_hash   IS 'BCrypt 哈希,12 轮';
COMMENT ON COLUMN user_account.is_super_admin  IS '系统超级管理员(绕过 workspaceId 注入)';

-- ------------------------------------------------------------
-- organization · 组织(最顶层租户)
-- 源:计划书 2213-2224 行
-- ------------------------------------------------------------
CREATE TABLE organization (
    id              BIGSERIAL PRIMARY KEY,
    org_id          VARCHAR(20) NOT NULL UNIQUE,          -- ORG-XXXXX
    name            VARCHAR(200) NOT NULL,
    industry        VARCHAR(50),
    plan            VARCHAR(20) NOT NULL DEFAULT 'free',  -- free/pro/enterprise
    max_members     INTEGER NOT NULL DEFAULT 15,
    max_storage_gb  INTEGER NOT NULL DEFAULT 100,
    owner_id        BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_organization_owner FOREIGN KEY (owner_id) REFERENCES user_account(id)
);

CREATE INDEX idx_organization_owner ON organization(owner_id);

COMMENT ON TABLE organization IS '组织(公司级租户,最顶层数据隔离单元)';

-- ------------------------------------------------------------
-- workspace · 工作区(组织下的项目/团队)
-- 源:计划书 2236-2245 行
-- ------------------------------------------------------------
CREATE TABLE workspace (
    id              BIGSERIAL PRIMARY KEY,
    workspace_id    VARCHAR(20) NOT NULL UNIQUE,          -- WS-XXXXX
    org_id          BIGINT NOT NULL,
    name            VARCHAR(200) NOT NULL,
    description     TEXT,
    created_by      BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_workspace_org     FOREIGN KEY (org_id)     REFERENCES organization(id),
    CONSTRAINT fk_workspace_creator FOREIGN KEY (created_by) REFERENCES user_account(id)
);

CREATE INDEX idx_workspace_org     ON workspace(org_id);
CREATE INDEX idx_workspace_creator ON workspace(created_by);

COMMENT ON TABLE workspace IS '工作区(组织下的团队/项目,第二层数据隔离)';

-- ------------------------------------------------------------
-- user_workspace_role · 用户-工作区-角色 多对多
-- 源:计划书 2340-2350 行
-- ------------------------------------------------------------
CREATE TABLE user_workspace_role (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL,
    workspace_id    BIGINT NOT NULL,
    org_id          BIGINT NOT NULL,
    role            VARCHAR(20) NOT NULL,
    -- org_admin/ws_admin/reviewer/creator/editor/operator
    joined_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    invited_by      BIGINT,
    CONSTRAINT fk_uwr_user      FOREIGN KEY (user_id)      REFERENCES user_account(id),
    CONSTRAINT fk_uwr_workspace FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_uwr_org       FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_uwr_inviter   FOREIGN KEY (invited_by)   REFERENCES user_account(id),
    CONSTRAINT uq_uwr_user_workspace UNIQUE (user_id, workspace_id),
    CONSTRAINT ck_uwr_role CHECK (role IN
        ('org_admin','ws_admin','reviewer','creator','editor','operator'))
);

CREATE INDEX idx_uwr_user      ON user_workspace_role(user_id);
CREATE INDEX idx_uwr_workspace ON user_workspace_role(workspace_id);
CREATE INDEX idx_uwr_org       ON user_workspace_role(org_id);
CREATE INDEX idx_uwr_role      ON user_workspace_role(role);

COMMENT ON TABLE user_workspace_role IS '用户在工作区内的角色(RBAC 第一层)';

-- ------------------------------------------------------------
-- role_permission · 角色-权限 映射(全局配置,无租户隔离)
-- 源:计划书 2353-2359 行
-- ------------------------------------------------------------
CREATE TABLE role_permission (
    id              BIGSERIAL PRIMARY KEY,
    role            VARCHAR(20) NOT NULL,
    permission      VARCHAR(50) NOT NULL,
    CONSTRAINT uq_role_permission UNIQUE (role, permission),
    CONSTRAINT ck_rp_role CHECK (role IN
        ('org_admin','ws_admin','reviewer','creator','editor','operator'))
);

CREATE INDEX idx_role_permission_role ON role_permission(role);

COMMENT ON TABLE role_permission IS '角色-权限 映射(RBAC 第二层,全局配置)';
