package com.reels.module.script.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V14 script 表行。shots_json 以 raw String 传递(PG JSONB ↔ text),
 * 由 service 层在 PUT 路径上用 Jackson 解析一次做 aggregate 计算。
 *
 * JOIN user_account 的 createdByName 用 service 层 listItem map 时填充,
 * row 本体不承载 JOIN 字段避免 mapper SQL 膨胀。
 */
@Data
public class ScriptRow {
    private Long id;
    private String scriptId;       // SCR-YYYY-MM-XXXXX
    private Long orgId;
    private Long workspaceId;
    private Long libraryId;        // nullable

    private String title;
    private String status;
    private String category;
    private String templateKey;
    private String currentVersion;

    private String shotsJson;      // raw JSON 文本,service 层 parse/stringify
    private String shotPreviews;   // V43 shot_previews::text · JSON 对象 {shotIndex: previewUrl}

    private Integer shotCount;
    private Integer wordCount;
    private Integer totalDuration;

    private Boolean isDeleted;
    private Long createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    // JOIN 字段(可选 · listByQuery / findById 会填)
    private String createdByName;
}
