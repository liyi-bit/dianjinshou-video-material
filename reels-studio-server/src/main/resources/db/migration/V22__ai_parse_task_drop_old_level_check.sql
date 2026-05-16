-- ============================================================
-- V22 · 移除旧约束 ck_aipt_level,V20 加的 ai_parse_task_level_check 接管
--
-- V20 想 drop 的是 ai_parse_task_level_check,但实际上原约束叫
-- ck_aipt_level,V20 的 IF EXISTS 静默通过,旧约束依然在生效,
-- 拒绝 'CAPTURE' 这个新值。这里显式 drop 掉。
-- ============================================================

ALTER TABLE ai_parse_task DROP CONSTRAINT IF EXISTS ck_aipt_level;
