package com.reels.module.tag.dto;

import lombok.Data;

@Data
public class CreateTagRequest {
    /** 标签名称,必填 */
    private String name;
    /** 分类(如 内容类型/目标人群/情绪风格/表现手法/业务标记),可选 */
    private String category;
    /** 颜色 #RRGGBB,可选 */
    private String color;
}
