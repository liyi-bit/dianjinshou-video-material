package com.reels.module.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class AiParseBatchResponse {
    /** 成功入队的 ai_parse_task.task_id 列表,顺序与 queuedAssetIds 对齐。 */
    private List<String> taskIds;
    /** 实际入队的 asset.id 列表(已过滤跨租户 / 不存在)。 */
    private List<Long> queuedAssetIds;
    /** 实际入队的级别 P1 / P2。 */
    private String level;
    /** 成功入队的条数(= taskIds.size)。 */
    private int queued;
    /** 跳过的条数(= 请求总数 - queued,通常是跨租户 / id 不存在)。 */
    private int skipped;
}
