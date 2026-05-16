-- V43 · 脚本分镜预览帧
-- 动机:脚本详情页 UI 预留了"预览帧"占位,但之前没有数据来源(AI 生成不返回图片,
-- 用户也没法手动上传),占位永远是空的。加一列存每个 shot 的预览帧 URL。
--
-- 设计要点:
--   · 放在 script 主表,按 {shotIndex: previewUrl} 的 JSON 对象存
--   · 不改 shots_json 结构,保留原有版本快照/AI 生成契约的兼容性
--   · 不在 script_version 快照预览帧:预览帧是"当前编辑中"的体验,版本回滚后允许丢失
--     (shotIndex 可能和旧版本不匹配,与其错位渲染不如让用户重传)
--   · 删分镜或重排时,前端负责同步更新此字段;后端只做替换式写入

ALTER TABLE script
    ADD COLUMN shot_previews JSONB NOT NULL DEFAULT '{}'::jsonb;

COMMENT ON COLUMN script.shot_previews
    IS '分镜预览帧 URL 映射 · JSON 对象 {shotIndex(string): previewUrl(string)} · 与 shots_json 解耦,版本快照不保留';
