package com.reels.module.settings.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST/PUT 请求内嵌对象,也用作 config jsonb 的 Jackson 序列化类型。
 * accessKey / secretKey 接收明文,GET 响应走 StorageConfigResponseDTO 脱敏。
 *
 * @JsonIgnoreProperties(ignoreUnknown=true) 防止 fe 注入额外字段(如 accessKey2 等)。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StorageConfigDTO {

    @Size(max = 500)
    private String endpoint;        // MinIO 必填;COS 可空(URL 由 region+bucket 自动推导)

    @NotBlank
    @Size(max = 100)
    private String bucket;

    @Size(max = 50)
    private String region;          // 可选

    @Size(max = 200)
    private String accessKey;       // 明文接收(M1-016 Q4 b1')

    @Size(max = 200)
    private String secretKey;       // 明文接收
}
