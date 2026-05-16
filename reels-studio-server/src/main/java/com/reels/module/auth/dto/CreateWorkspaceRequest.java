package com.reels.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateWorkspaceRequest {

    @NotBlank(message = "工作区名称不能为空")
    @Size(max = 200, message = "工作区名称不能超过 200 字符")
    private String name;

    private String description;

    /** 'team' | 'personal'，默认 'team' */
    private String type = "team";
}
