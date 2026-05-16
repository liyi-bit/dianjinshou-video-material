package com.reels.module.team.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * GET /api/v1/team/members query binding。
 * Controller 用 @Valid 而非 @RequestBody(GET 无 body)。
 */
@Data
public class TeamMemberQuery {

    @Min(1)
    private Integer page = 1;

    @Min(1)
    @Max(100)
    private Integer size = 20;

    @Size(max = 100)
    private String keyword;

    @Pattern(regexp = "org_admin|ws_admin|reviewer|creator|editor|operator",
             message = "角色不合法")
    private String role;
}
