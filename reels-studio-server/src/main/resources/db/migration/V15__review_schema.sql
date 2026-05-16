-- V15 · M2-Sprint2 TASK-M2-006 审核 schema
-- 表:review(主表) + review_comment(批注) + review_annotation(成片画面批注)
-- 设计要点:
--   · polymorphic target · review.target_type(script|final) + target_id(无物理 FK)
--   · 租户冗余 · 三张表全部挂 org_id + workspace_id NOT NULL,@TenantScoped 直用
--   · 修订 7 · urgency 3 级 `low/normal/high`(对齐 dev book 加急/正常/不急)
--   · 改造 9 · severity 3 级 `critical/suggestion/positive` · status 5 态 · 回复链 parent_comment_id
--   · UX-10 · review_comment.mentioned_user_ids BIGINT[] · GIN 索引 · M1-017 通知消费
--   · ON DELETE CASCADE · review 删连带 comment + annotation 清掉(M2 走软删,CASCADE 兜底)
--   · review.target_id 指 script.id(M2-001)或 finals.id(M2-011 未建)· service 层校验存在性

-- ------------------------------------------------------------
-- 1. review · 审核主表
-- ------------------------------------------------------------
CREATE TABLE review (
    id                 BIGSERIAL PRIMARY KEY,
    review_id          VARCHAR(30) NOT NULL UNIQUE,          -- REV-YYYY-MM-XXXXX
    org_id             BIGINT NOT NULL,
    workspace_id       BIGINT NOT NULL,

    target_type        VARCHAR(20) NOT NULL,                 -- 'script' | 'final'
    target_id          BIGINT NOT NULL,                      -- polymorphic · 无物理 FK
    target_version     VARCHAR(20),                          -- 冗余:提交时 script.current_version / final.version

    submitter_id       BIGINT NOT NULL,                      -- 提交审核的人
    reviewer_id        BIGINT,                               -- 分派的审核人 · M2-007 填 · nullable
    urgency            VARCHAR(10) NOT NULL DEFAULT 'normal',
    note               VARCHAR(500),                          -- 提交附言

    status             VARCHAR(20) NOT NULL DEFAULT 'pending',
    -- pending → in_review → approved/conditional/rejected(改造 9 状态机)

    verdict            VARCHAR(20),                          -- 结论 · 仅 3 终态之一,非终态为 null
    summary            TEXT,                                 -- 结论评语(修订 7 总体评语)
    resolved_comments  INTEGER NOT NULL DEFAULT 0,           -- 冗余:resolved=true 的批注数
    total_comments     INTEGER NOT NULL DEFAULT 0,           -- 冗余:本 review 的批注数

    is_deleted         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at        TIMESTAMPTZ,                          -- verdict 提交时间

    CONSTRAINT fk_review_org         FOREIGN KEY (org_id)        REFERENCES organization(id),
    CONSTRAINT fk_review_workspace   FOREIGN KEY (workspace_id)  REFERENCES workspace(id),
    CONSTRAINT fk_review_submitter   FOREIGN KEY (submitter_id)  REFERENCES user_account(id),
    CONSTRAINT fk_review_reviewer    FOREIGN KEY (reviewer_id)   REFERENCES user_account(id),
    CONSTRAINT ck_review_target_type CHECK (target_type IN ('script','final')),
    CONSTRAINT ck_review_urgency     CHECK (urgency IN ('low','normal','high')),
    CONSTRAINT ck_review_status      CHECK (status IN ('pending','in_review','approved','conditional','rejected')),
    CONSTRAINT ck_review_verdict     CHECK (verdict IS NULL OR verdict IN ('approved','conditional','rejected'))
);

CREATE INDEX idx_review_workspace  ON review(workspace_id)                WHERE is_deleted = FALSE;
CREATE INDEX idx_review_org        ON review(org_id);
CREATE INDEX idx_review_target     ON review(target_type, target_id)      WHERE is_deleted = FALSE;
CREATE INDEX idx_review_status     ON review(workspace_id, status)        WHERE is_deleted = FALSE;
CREATE INDEX idx_review_reviewer   ON review(reviewer_id, workspace_id)   WHERE reviewer_id IS NOT NULL AND is_deleted = FALSE;
CREATE INDEX idx_review_submitter  ON review(submitter_id, workspace_id)  WHERE is_deleted = FALSE;
CREATE INDEX idx_review_pending    ON review(workspace_id, urgency, created_at)
    WHERE status IN ('pending','in_review') AND is_deleted = FALSE;

COMMENT ON TABLE  review                    IS 'M2-006 审核主表 · polymorphic target(script|final)';
COMMENT ON COLUMN review.review_id          IS '业务码 REV-YYYY-MM-XXXXX,app 层 on-insert 生成(同 asset/script pattern)';
COMMENT ON COLUMN review.target_type        IS 'script=脚本审核 / final=成片审核(M2-011 后才有)';
COMMENT ON COLUMN review.target_id          IS 'script.id 或 finals.id · 无物理 FK,service 层校验存在性';
COMMENT ON COLUMN review.target_version     IS '提交时快照的 target 版本号 · M2-007 用';
COMMENT ON COLUMN review.urgency            IS '修订 7 · low=不急/normal=正常/high=加急 · 审核列表按 urgency+created_at 排序';
COMMENT ON COLUMN review.status             IS '改造 9 状态机 · pending/in_review/approved/conditional/rejected';
COMMENT ON COLUMN review.verdict            IS '结论 · 仅 3 终态(approved/conditional/rejected)· 非终态为 null';
COMMENT ON COLUMN review.resolved_comments  IS '冗余汇总 · 已处理批注数 · M2-007 verdict 提交时刷新';
COMMENT ON COLUMN review.total_comments     IS '冗余汇总 · 本 review 的批注数(含已删软的不计)';

-- ------------------------------------------------------------
-- 2. review_comment · 审核批注
-- ------------------------------------------------------------
CREATE TABLE review_comment (
    id                  BIGSERIAL PRIMARY KEY,
    review_id           BIGINT NOT NULL,
    org_id              BIGINT NOT NULL,                      -- 冗余(查询 + @TenantScoped)
    workspace_id        BIGINT NOT NULL,                      -- 冗余

    parent_comment_id   BIGINT,                                -- 回复链 · nullable · 改造 9 P07「回复」

    shot_index          INTEGER,                               -- 脚本审核定位(分镜编号)· 成片审核为 null
    timestamp_seconds   NUMERIC(10,3),                          -- 成片审核定位(视频时间戳秒,3 位小数)· 脚本审核为 null

    severity            VARCHAR(20) NOT NULL DEFAULT 'suggestion',
    content             TEXT NOT NULL,
    mentioned_user_ids  BIGINT[] NOT NULL DEFAULT '{}',        -- UX-10 @mention · M1-017 通知消费

    resolved            BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at         TIMESTAMPTZ,
    resolved_by         BIGINT,

    author_id           BIGINT NOT NULL,
    is_deleted          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_comment_review      FOREIGN KEY (review_id)        REFERENCES review(id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_org         FOREIGN KEY (org_id)           REFERENCES organization(id),
    CONSTRAINT fk_comment_workspace   FOREIGN KEY (workspace_id)     REFERENCES workspace(id),
    CONSTRAINT fk_comment_parent      FOREIGN KEY (parent_comment_id) REFERENCES review_comment(id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_author      FOREIGN KEY (author_id)        REFERENCES user_account(id),
    CONSTRAINT fk_comment_resolved_by FOREIGN KEY (resolved_by)      REFERENCES user_account(id),
    CONSTRAINT ck_comment_severity    CHECK (severity IN ('critical','suggestion','positive'))
);

CREATE INDEX idx_comment_review      ON review_comment(review_id, created_at ASC) WHERE is_deleted = FALSE;
CREATE INDEX idx_comment_parent      ON review_comment(parent_comment_id)         WHERE parent_comment_id IS NOT NULL;
CREATE INDEX idx_comment_workspace   ON review_comment(workspace_id)              WHERE is_deleted = FALSE;
CREATE INDEX idx_comment_shot        ON review_comment(review_id, shot_index)
    WHERE shot_index IS NOT NULL AND is_deleted = FALSE;
CREATE INDEX idx_comment_unresolved  ON review_comment(review_id)
    WHERE resolved = FALSE AND is_deleted = FALSE;
CREATE INDEX idx_comment_mentioned   ON review_comment USING GIN (mentioned_user_ids);

COMMENT ON TABLE  review_comment                   IS 'M2-006 审核批注 · 支持脚本按分镜 + 成片按时间戳 · 回复链 + @mention';
COMMENT ON COLUMN review_comment.shot_index        IS '脚本审核:指向 script.shots[index] · 成片审核为 null';
COMMENT ON COLUMN review_comment.timestamp_seconds IS '成片审核:视频时间戳(秒,3 位小数)· 脚本审核为 null';
COMMENT ON COLUMN review_comment.severity          IS '改造 9 P07 严重度 · critical=严重/suggestion=建议/positive=正面';
COMMENT ON COLUMN review_comment.mentioned_user_ids IS 'UX-10 @mention 数组 · M2-007 批注 API 填充 · M1-017 NotificationProducer 消费派发';
COMMENT ON COLUMN review_comment.parent_comment_id  IS '回复链 · null=顶层批注 · 非 null=回复某条批注';

-- ------------------------------------------------------------
-- 3. review_annotation · 成片画面批注(Konva 坐标)
-- ------------------------------------------------------------
CREATE TABLE review_annotation (
    id                BIGSERIAL PRIMARY KEY,
    review_id         BIGINT NOT NULL,
    comment_id        BIGINT NOT NULL,                        -- 一批注 = 一评论
    org_id            BIGINT NOT NULL,                         -- 冗余
    workspace_id      BIGINT NOT NULL,                         -- 冗余

    shape_type        VARCHAR(20) NOT NULL,                    -- rect/arrow/text/circle
    coordinates       JSONB NOT NULL,                          -- Konva 属性
    timestamp_seconds NUMERIC(10,3) NOT NULL,                  -- 视频时间戳(必填 · 定位)

    author_id         BIGINT NOT NULL,
    is_deleted        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_anno_review     FOREIGN KEY (review_id)    REFERENCES review(id)         ON DELETE CASCADE,
    CONSTRAINT fk_anno_comment    FOREIGN KEY (comment_id)   REFERENCES review_comment(id) ON DELETE CASCADE,
    CONSTRAINT fk_anno_org        FOREIGN KEY (org_id)       REFERENCES organization(id),
    CONSTRAINT fk_anno_workspace  FOREIGN KEY (workspace_id) REFERENCES workspace(id),
    CONSTRAINT fk_anno_author     FOREIGN KEY (author_id)    REFERENCES user_account(id),
    CONSTRAINT ck_anno_shape_type CHECK (shape_type IN ('rect','arrow','text','circle'))
);

CREATE INDEX idx_anno_review  ON review_annotation(review_id, timestamp_seconds ASC) WHERE is_deleted = FALSE;
CREATE INDEX idx_anno_comment ON review_annotation(comment_id);

COMMENT ON TABLE  review_annotation             IS 'M2-006 成片画面批注 · 改造 9 · Konva 坐标 + 视频时间戳 · M2-009 UI 使用';
COMMENT ON COLUMN review_annotation.coordinates IS 'Konva 属性 JSONB · rect={x,y,w,h,rotation} / arrow={points:[x1,y1,x2,y2]} / text={x,y,text} / circle={x,y,r}';
COMMENT ON COLUMN review_annotation.comment_id  IS '一画面批注必关联一条 review_comment · Konva 画面操作的文字说明存 comment.content';
