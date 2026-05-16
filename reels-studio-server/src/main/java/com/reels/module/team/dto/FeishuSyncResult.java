package com.reels.module.team.dto;

import lombok.Data;

/**
 * POST /api/v1/team/sync-feishu 响应。M1 固定 `success=false`,M2+ 会真返同步 diff 数字。
 */
@Data
public class FeishuSyncResult {
    private Boolean success;
    private String reason;
    private Integer added;
    private Integer updated;
    private Integer removed;
}
