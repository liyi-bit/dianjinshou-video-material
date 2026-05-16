-- V28 · 口播稿(P1) 独立状态字段
-- 原设计把 P1 Whisper 完成也翻到 analysis_status='done'，导致素材列表"已解析"徽章被 P1 污染。
-- 本次迁移：拆出 transcript_status 独立字段跟踪 P1，analysis_status 仅反映 AI 解析(P2)。

ALTER TABLE asset ADD COLUMN transcript_status VARCHAR(16) NOT NULL DEFAULT 'not_parsed';
COMMENT ON COLUMN asset.transcript_status IS '口播稿(P1) 独立状态：not_parsed/pending/analyzing/done/failed';

-- 存量回填：已有 whisper_srt 的素材标记 transcript_status=done
UPDATE asset
   SET transcript_status = 'done'
 WHERE id IN (
     SELECT DISTINCT asset_id FROM ai_analysis_result
      WHERE whisper_srt IS NOT NULL AND whisper_srt <> ''
 );

-- 存量回落：analysis_status=done 但 analysis_level 不是 P2 的素材 → 回退为 not_parsed
-- （这些素材此前只是被 P1 误翻成 done）
UPDATE asset
   SET analysis_status = 'not_parsed'
 WHERE analysis_status = 'done'
   AND (analysis_level IS NULL OR analysis_level <> 'P2');
