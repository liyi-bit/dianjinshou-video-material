package com.reels.module.auth.dto;

import com.reels.module.auth.entity.UserWorkspaceView;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class WorkspaceDTO {
    private Long id;
    private String workspaceId;   // WS-XXXXX
    private String name;
    private String description;
    private String type;          // 'personal' | 'team',V9 起
    private Long orgId;
    private String orgCode;       // ORG-XXXXX
    private String orgName;

    /**
     * 用户在该 workspace 的角色。
     * v3.5 spec 字段名是 myRole;为兼容旧前端,role 字段保留(新代码请用 myRole)。
     */
    private String role;
    private String myRole;

    private OffsetDateTime lastAccessedAt;
    private Long memberCount;
    private StatsDTO stats;

    @Data
    public static class StatsDTO {
        /** 工作区下未删除的素材数(实时聚合,M1-015 起返回) */
        private Long assetCount;
        /** 脚本数。M2 script 表上线前固定 0,等 M2 改为真实 COUNT */
        private Long scriptCount;
        /** 成片数。M2 final 表上线前固定 0,M2 改为真实 COUNT */
        private Long finalCount;
    }

    public static WorkspaceDTO from(UserWorkspaceView v) {
        WorkspaceDTO d = new WorkspaceDTO();
        d.id = v.getWorkspaceId();
        d.workspaceId = v.getWorkspaceCode();
        d.name = v.getWorkspaceName();
        d.description = v.getWorkspaceDescription();
        d.type = v.getWorkspaceType();
        d.orgId = v.getOrgId();
        d.orgCode = v.getOrgCode();
        d.orgName = v.getOrgName();
        d.role = v.getRole();
        d.myRole = v.getRole();
        d.lastAccessedAt = v.getLastAccessedAt();
        d.memberCount = v.getMemberCount();

        StatsDTO s = new StatsDTO();
        s.setAssetCount(v.getAssetCount() == null ? 0L : v.getAssetCount());
        s.setScriptCount(0L);  // M2 script 表上线前 0
        s.setFinalCount(0L);   // M2 final 表上线前 0
        d.stats = s;

        return d;
    }
}
