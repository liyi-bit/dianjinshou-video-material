-- V36 · 清除 V20 遗留的 ai_parse_task_level_check 约束
--
-- 背景：V20 添加了约束 ai_parse_task_level_check（仅含 P0/P1/P2/P3/CAPTURE）。
-- V34 误以为当前约束名为 ck_ai_parse_task_level，用 IF EXISTS DROP 静默通过，
-- 导致数据库同时存在两个 level CHECK 约束：
--   1. ai_parse_task_level_check（V20，不含 HOTSPOT/SCRIPT_GEN）← 阻塞 INSERT
--   2. ck_ai_parse_task_level（V34，含全部 level）
-- 本迁移删除旧约束，只保留 V34 的完整约束。

ALTER TABLE ai_parse_task DROP CONSTRAINT IF EXISTS ai_parse_task_level_check;
