-- V35 · SCRIPT_GEN 纯描述模式：asset_id 改为可空
ALTER TABLE ai_parse_task ALTER COLUMN asset_id DROP NOT NULL;

COMMENT ON COLUMN ai_parse_task.asset_id IS
    'AI 解析/生成任务关联的素材 ID；SCRIPT_GEN 纯描述模式时为 NULL';
