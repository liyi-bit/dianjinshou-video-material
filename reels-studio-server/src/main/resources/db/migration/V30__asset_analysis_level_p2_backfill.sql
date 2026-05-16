-- V30 · 回填历史错误降级的 asset.analysis_level
--
-- 背景:
--   在 Bug 修复之前(2026-04-14),AiAnalysisPipeline.runP1() 会无条件把
--   asset.analysis_level 盖写成 'P1'。如果用户先跑 P2 后跑 P1,这个列
--   就从 'P2' 被降级成 'P1',导致 AssetQueryService.getDetail 的旧守卫
--   "P2".equals(analysisLevel) 不通过,视觉数据被藏起来。
--
--   现在读路径守卫已去掉,也不再依赖这个字段加载 P2 数据,所以本迁移
--   不是功能必需 —— 主要是清理历史残值,让 asset.analysis_level 列重新
--   等价于"视觉管线最高级别"的原初语义。
--
-- 规则:
--   只回填"ai_analysis_result 里存在 level='P2' 行,但 asset.analysis_level
--   不是 'P2'"的素材。不回填单跑过 P1 的素材(它们本来就该保留较低级别)。

UPDATE asset a
   SET analysis_level = 'P2',
       updated_at     = NOW()
 WHERE a.analysis_level IS DISTINCT FROM 'P2'
   AND EXISTS (
       SELECT 1
         FROM ai_analysis_result r
        WHERE r.asset_id = a.id
          AND r.level    = 'P2'
   );
