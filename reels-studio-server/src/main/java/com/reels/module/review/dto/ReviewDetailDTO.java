package com.reels.module.review.dto;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

@Data
public class ReviewDetailDTO {
    private Long id;
    private String reviewId;
    private String targetType;
    private Long targetId;
    private String targetTitle;
    private String targetVersion;

    private Long submitterId;
    private String submitterName;
    private Long reviewerId;
    private String reviewerName;

    private String urgency;
    private String status;
    private String verdict;
    private String summary;
    private Integer score;            // V29 · 审核评分 1-5,可空
    private String note;

    private Integer totalComments;
    private Integer resolvedComments;

    /** 成片审核时(targetType='final')回填 finals.script_id,供前端侧栏拉脚本做视频-分镜同步;其余场景 null */
    private Long scriptId;
    /** 成片审核时(targetType='final')回填 script.title,快速展示关联脚本名;其余场景 null */
    private String scriptTitle;

    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private OffsetDateTime resolvedAt;

    /** 改造 11:同 target 上一次 rejected 评审的退回原因(submitVerdict 写入的 summary)。 */
    private String lastRejectReason;
    /** 同 target 上一次 rejected 的版本号(如 v1.0)。 */
    private String lastRejectVersion;
    /** 同 target 上一次 rejected 的审核人姓名。 */
    private String lastRejectReviewer;
    /** 同 target 上一次 rejected 的完成时间。 */
    private OffsetDateTime lastRejectAt;

    private List<ReviewCommentDTO> comments;
}
