-- V37: ai_parse_task 新增 user_id 列，用于 SCRIPT_GEN 等需要记录发起人的任务
-- SCRIPT_GEN 在 Worker 线程里运行，需要 userId 来满足 script.created_by NOT NULL 约束

ALTER TABLE ai_parse_task
    ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES user_account(id);

COMMENT ON COLUMN ai_parse_task.user_id IS '发起任务的用户 ID；Worker 处理时注入 TenantContext.userId()';
