package com.reels.module.review.service;

import com.reels.module.notification.entity.NotificationPayload;
import com.reels.module.notification.service.NotificationProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * M2-007 审核模块通知辅助 · 复用 M1-017 NotificationProducer。
 *
 * UX-10 · 评论 mentioned_user_ids 非空时异步通知(type="mention")。
 * 当前实装为同步调用(保持与 addComment 事务一致性),失败则整体回滚。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewNotificationService {

    private final NotificationProducer producer;

    /**
     * 审核提交通知 · 通知被指派的 reviewer(type=review)。
     * 若 reviewerId 为 null 则跳过(待认领状态)。
     */
    public void notifyReviewSubmitted(Long orgId, Long workspaceId,
                                      Long reviewId, String reviewBusinessId,
                                      String targetTitle, String targetType,
                                      Long submitterId, String submitterName,
                                      Long reviewerId) {
        if (reviewerId == null) return;
        if (reviewerId.equals(submitterId)) return; // 提交人=审核人时不通知自己

        String type = targetType != null && targetType.equals("final") ? "成品" : "脚本";
        String title = (submitterName == null ? "有人" : submitterName)
                + " 提交了" + type + "审核：" + trimTitle(targetTitle);
        String link = "/review/" + reviewId;

        try {
            producer.send(orgId, workspaceId, reviewerId, "review",
                    title, "", link, null, new NotificationPayload());
        } catch (Exception e) {
            log.warn("[review/notify] submit notify failed reviewerId={} reviewId={}",
                    reviewerId, reviewBusinessId, e);
        }
    }

    /**
     * 审核结论通知 · 通知提交人(type=review)。
     * approved / conditional / rejected 均通知。
     */
    public void notifyVerdictGiven(Long orgId, Long workspaceId,
                                   Long reviewId, String reviewBusinessId,
                                   String targetTitle, String verdict,
                                   Long reviewerId, String reviewerName,
                                   Long submitterId) {
        if (submitterId == null) return;
        if (submitterId.equals(reviewerId)) return; // 提交人=审核人时不通知自己

        String verdictLabel = switch (verdict) {
            case "approved"    -> "通过";
            case "conditional" -> "有条件通过";
            case "rejected"    -> "退回修改";
            default            -> verdict;
        };
        String title = (reviewerName == null ? "审核员" : reviewerName)
                + " 对「" + trimTitle(targetTitle) + "」作出审核结论：" + verdictLabel;
        String link = "/review/" + reviewId;

        try {
            producer.send(orgId, workspaceId, submitterId, "review",
                    title, "", link, null, new NotificationPayload());
        } catch (Exception e) {
            log.warn("[review/notify] verdict notify failed submitterId={} reviewId={}",
                    submitterId, reviewBusinessId, e);
        }
    }

    private String trimTitle(String title) {
        if (title == null) return "";
        return title.length() > 30 ? title.substring(0, 30) + "…" : title;
    }

    public void notifyMentioned(Long orgId,
                                Long workspaceId,
                                Long reviewId,
                                String reviewBusinessId,
                                Long authorId,
                                String authorName,
                                String snippet,
                                List<Long> mentionedUserIds) {
        if (mentionedUserIds == null || mentionedUserIds.isEmpty()) return;

        String title = (authorName == null ? "有人" : authorName) + " 在审核中 @ 了你";
        String body = snippet == null ? ""
                : snippet.length() > 120 ? snippet.substring(0, 120) + "…" : snippet;
        String link = "/review/" + reviewId;

        for (Long uid : mentionedUserIds) {
            if (uid == null || uid.equals(authorId)) continue; // 不通知自己
            try {
                producer.send(orgId, workspaceId, uid, "mention",
                        title, body, link, null, new NotificationPayload());
            } catch (Exception e) {
                log.warn("[review/notify] mention send failed user={} reviewId={}",
                        uid, reviewBusinessId, e);
                // 继续下一个 user,不 rethrow(mention 是 best-effort,不阻断 addComment)
            }
        }
    }
}
