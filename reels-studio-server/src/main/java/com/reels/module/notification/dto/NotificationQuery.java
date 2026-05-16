package com.reels.module.notification.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * GET /api/v1/notifications query binding。
 * type 允许 "all" 入口(brainstorming Q3 b · service 层视作 null)。
 */
@Data
public class NotificationQuery {

    @Min(1)
    private Integer page = 1;

    @Min(1)
    @Max(100)
    private Integer size = 20;

    @Pattern(regexp = "review|capture|system|mention|all",
             message = "type 不合法,允许值:review|capture|system|mention|all")
    private String type;

    private Boolean unread;
}
