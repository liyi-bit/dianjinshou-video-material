package com.reels.module.asset.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 批量操作结果 · 素材批量软删 / 恢复。
 * deleted: 实际生效行数;skipped: 越权或已处于目标状态的数量。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchOpResultDTO {
    private int affected;
    private int skipped;
}
