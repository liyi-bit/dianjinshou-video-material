package com.reels.module.team.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateMemberNotesRequest {

    /** 允许空字符串 = 清空备注；null 也视为清空 */
    @Size(max = 500, message = "备注不超过 500 字")
    private String notes;
}
