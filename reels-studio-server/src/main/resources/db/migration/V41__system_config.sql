-- =====================================================================
-- ⚠ 文件名 V41__system_config.sql 但实际建的表叫 global_config —— 不要按文件名找表!
--   实际表名 = global_config
--   原因:文件名沿用早期命名(讨论"系统配置"),建表前才确定区别于
--        V6 的租户级 system_config,改表名为 global_config,文件名因 Flyway
--        已应用无法重命名,只能通过本注释标注。
-- =====================================================================
-- 系统级全局配置表（超管专属），区别于租户级 system_config
-- 使用 IF NOT EXISTS:DATA-001 修注释会改变 Flyway checksum,
-- 通过 DELETE flyway_schema_history 让本迁移重新登记 + IF NOT EXISTS 兜底已存在表。
CREATE TABLE IF NOT EXISTS global_config (
    key        VARCHAR(100) PRIMARY KEY,
    value      TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE global_config IS '系统级全局配置，超管专属，key-value 结构';
COMMENT ON COLUMN global_config.key IS '配置键，如 yunwu.api-key';
COMMENT ON COLUMN global_config.value IS '配置值，明文存储';
