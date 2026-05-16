-- ============================================================
-- V23__ai_parse_task_engine.sql
-- M2 · AI 解析多引擎策略
--
-- 新增 ai_parse_task.engine 列:记录用户触发时选择的引擎 code。
-- 已知值(随 yml 可扩展,不做 CHECK 约束):
--   qwen-vl-max-direct       直连 DashScope
--   yunwu-gpt-4o             GPT-4o (云雾)
--   yunwu-claude-sonnet      Claude 3.5 Sonnet (云雾)
--   yunwu-gemini-pro         Gemini 2.5 Pro (云雾)
--   yunwu-qwen-vl-max        通义千问 VL Max (云雾)
--   yunwu-glm-4v             智谱 GLM-4V (云雾)
--   stub                     本地调试回退
--
-- 存量任务 engine 为 NULL,Pipeline 读 null 时走 reels.ai.vision.default-engine。
-- ============================================================

ALTER TABLE ai_parse_task
    ADD COLUMN engine VARCHAR(60);

COMMENT ON COLUMN ai_parse_task.engine IS
    'M2:视觉引擎 code。NULL = 按默认引擎跑;非 NULL = 用户显式选择。P0/P1 任务不读此列。';
