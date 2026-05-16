package com.reels.module.script.entity;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * V14 script_version 表行。与 ScriptRow 类似 · shots_json raw String。
 */
@Data
public class ScriptVersionRow {
    private Long id;
    private Long scriptRefId;      // FK → script.id
    private String version;

    private String title;
    private String shotsJson;
    private Integer shotCount;
    private Integer wordCount;
    private Integer totalDuration;

    private String source;         // manual | submit
    private String note;

    private Long createdBy;
    private OffsetDateTime createdAt;

    // JOIN 字段(可选)
    private String createdByName;
}
