-- V18: AI 解析任务进度追踪字段
-- P2 重制(2026-04-12)：给 ai_parse_task 加进度百分比和阶段消息

ALTER TABLE ai_parse_task
    ADD COLUMN IF NOT EXISTS progress        SMALLINT DEFAULT 0,
    ADD COLUMN IF NOT EXISTS progress_message TEXT;

COMMENT ON COLUMN ai_parse_task.progress IS '解析进度百分比 0-100';
COMMENT ON COLUMN ai_parse_task.progress_message IS '当前阶段描述，如"正在提取关键帧…"';
