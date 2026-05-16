package com.reels.module.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AiParseSingleResponse {
    /** AI-TASK-XXXXXXXX 任务 ID(ai_parse_task.task_id)*/
    private String taskId;
    /** 实际入队级别 P1 / P2 */
    private String level;
    /** 任务状态 pending(刚入队) */
    private String status;
}
