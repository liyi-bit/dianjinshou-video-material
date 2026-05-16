-- ============================================================
-- V20 · 浏览器插件采集任务化(P3.6)
--
-- 扩展 ai_parse_task.level 接受新值 'CAPTURE',表示「浏览器插件视频拉取」任务。
-- 这条任务由 AiTaskWorker 消费,跑 AssetMediaFetcher.fetchToLocal +
-- runP0Probe(从 runP0Sync 抽出的不吞异常版),把占位 asset 行补全。
--
-- 设计理由:不引入新表,复用 ai_parse_task 的 status/cancel/delete/error_message
-- 全套基础设施,前端可直接复用 AiParseDialog 任务面板加 tab 切换。
-- ============================================================

-- 1. 拆掉旧的 level check constraint(可能不存在,IF EXISTS 容错)
ALTER TABLE ai_parse_task DROP CONSTRAINT IF EXISTS ai_parse_task_level_check;

-- 2. 重建,接受新 level 'CAPTURE'
ALTER TABLE ai_parse_task
    ADD CONSTRAINT ai_parse_task_level_check
    CHECK (level IN ('P0', 'P1', 'P2', 'P3', 'CAPTURE'));

COMMENT ON COLUMN ai_parse_task.level IS '任务级别:P0/P1/P2/P3 = AI 解析,CAPTURE = 浏览器插件视频拉取(P3.6)';
