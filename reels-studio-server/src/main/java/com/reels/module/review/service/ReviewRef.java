package com.reels.module.review.service;

/**
 * createReviewForScript / createReviewForFinal 的返回值:包含数字 pk 和业务码。
 */
public record ReviewRef(Long id, String reviewId) {}
