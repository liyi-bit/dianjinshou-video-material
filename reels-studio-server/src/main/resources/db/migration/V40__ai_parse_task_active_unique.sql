-- V40 · ai_parse_task 幂等守卫：局部唯一索引
--
-- 防止并发请求对同一 asset+level 重复入队（pending/running 状态）。
-- SCRIPT_GEN 任务 asset_id 可为 NULL，NULL 在唯一索引中天然互不冲突，
-- 故用 WHERE asset_id IS NOT NULL 将其排除在约束之外。

CREATE UNIQUE INDEX IF NOT EXISTS uix_ai_parse_task_active
    ON ai_parse_task (asset_id, level)
    WHERE status IN ('pending', 'running')
      AND asset_id IS NOT NULL;

COMMENT ON INDEX uix_ai_parse_task_active IS
    '同一素材同一级别不允许同时存在多个活跃（pending/running）任务；SCRIPT_GEN(asset_id=NULL) 不受约束';
