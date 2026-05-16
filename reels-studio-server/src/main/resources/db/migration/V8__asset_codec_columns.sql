-- ============================================================
-- V8__asset_codec_columns.sql
-- M1-Sprint3 · M1-012 中段联调:asset 表加 video_codec / audio_codec 列
--
-- 来源:
--   - fe→be handoff 2026-04-11-fe-to-be-asset-detail-endpoint.md
--     字段 7/8(可选)。be 详情端点交付时承诺「等 M1-012 ffprobe 落 V8 列再补」
--   - FFprobeService.ProbeResult 已经在解析阶段拿到 videoCodec / audioCodec,
--     仅是 V4 schema 没有对应列接住
--
-- 写入路径:
--   AiAnalysisPipeline.runP0 → AssetWriteMapper.updateProbeResult
--   (V8 后扩展该方法签名增加两个 @Param)
--
-- 不做的事:
--   - NOT NULL 约束(老数据无 codec,允许 NULL)
--   - DEFAULT(明确 NULL 表示「未跑过 ffprobe」)
--   - 列长度走 VARCHAR(50),覆盖 ffprobe 常见 codec_name(h264 / hevc / av1 / aac / opus 等)
-- ============================================================

ALTER TABLE asset
    ADD COLUMN video_codec VARCHAR(50),
    ADD COLUMN audio_codec VARCHAR(50);

COMMENT ON COLUMN asset.video_codec IS 'ffprobe video stream codec_name(h264/hevc/av1...),M1-012 P0 写入';
COMMENT ON COLUMN asset.audio_codec IS 'ffprobe audio stream codec_name(aac/opus/mp3...),M1-012 P0 写入';
