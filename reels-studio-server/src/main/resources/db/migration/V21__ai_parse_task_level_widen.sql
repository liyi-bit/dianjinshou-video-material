-- ============================================================
-- V21 · 扩 ai_parse_task.level 列宽以容纳 'CAPTURE'(7 字符)
--
-- V20 加了 CHECK constraint 接受 'CAPTURE',但忘了原列定义是
-- VARCHAR(4) —— 容不下 'CAPTURE',插入时 PostgreSQL 抛
-- "value too long for type character varying(4)"。
-- ============================================================

ALTER TABLE ai_parse_task
    ALTER COLUMN level TYPE VARCHAR(16);
