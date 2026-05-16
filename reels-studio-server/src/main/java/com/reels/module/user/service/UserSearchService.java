package com.reels.module.user.service;

import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.user.dto.UserSearchItemDTO;
import com.reels.module.user.mapper.UserSearchMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * M1-015 Q6 a · 当前 org 内的用户搜索服务。
 *
 * keyword 最小长度 1(trim 非空)· 支持中文单字姓氏搜索
 * LIMIT 兜底最大 20,防大结果集
 */
@Service
@RequiredArgsConstructor
public class UserSearchService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 20;

    private final UserSearchMapper mapper;

    public List<UserSearchItemDTO> search(String keyword, Integer limit) {
        Long orgId = TenantContext.orgId();
        Long wsId = TenantContext.workspaceId();
        if (orgId == null || wsId == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }

        if (keyword == null) return List.of();
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) return List.of();

        int safeLimit = (limit == null || limit < 1) ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        return mapper.searchByKeyword(orgId, wsId, trimmed, safeLimit);
    }
}
