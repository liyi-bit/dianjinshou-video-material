-- V34 · ai_parse_task 新增 SCRIPT_GEN level + script_id 列

-- 1. 重建 level CHECK 约束，加入 SCRIPT_GEN
ALTER TABLE ai_parse_task DROP CONSTRAINT IF EXISTS ck_ai_parse_task_level;
ALTER TABLE ai_parse_task
    ADD CONSTRAINT ck_ai_parse_task_level
    CHECK (level IN ('P0','P1','P2','P3','CAPTURE','HOTSPOT','SCRIPT_GEN'));

-- 2. 新列：脚本生成完成后写入生成的 script.id
ALTER TABLE ai_parse_task
    ADD COLUMN IF NOT EXISTS script_id BIGINT;

COMMENT ON COLUMN ai_parse_task.script_id IS
    '脚本生成任务完成后写入的 script.id，其他 level 为 NULL';
COMMENT ON COLUMN ai_parse_task.level IS
    '任务级别: P0/P1/P2/P3=AI解析, CAPTURE=插件拉取, HOTSPOT=爆款解析, SCRIPT_GEN=脚本生成';
