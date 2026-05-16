package com.reels.module._test;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.common.tenant.RequireSuperAdmin;
import com.reels.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * TASK-M1-003 · RBAC + 租户隔离演示端点。
 * 仅 M1 阶段用于 curl/QA 校验,M2 前可删除或移到 /admin/ 命名空间。
 */
@RestController
@RequestMapping("/api/v1/_test")
@RequiredArgsConstructor
public class TestRbacController {

    private final TestTenantMapper testTenantMapper;

    /** 需要登录但不需要具体权限,用于确认 Sa-Token login-check 链路正确 */
    @GetMapping("/needs-login")
    public Result<Map<String, Object>> needsLogin() {
        return Result.ok(whoamiPayload());
    }

    /** 需要 library:manage 权限(org_admin/ws_admin 才有) */
    @GetMapping("/needs-library-manage")
    @RequirePermission("library:manage")
    public Result<Map<String, Object>> needsLibraryManage() {
        Map<String, Object> m = whoamiPayload();
        m.put("grantedBy", "library:manage");
        return Result.ok(m);
    }

    /** 仅超管可访问 */
    @GetMapping("/needs-super-admin")
    @RequireSuperAdmin
    public Result<Map<String, Object>> needsSuperAdmin() {
        Map<String, Object> m = whoamiPayload();
        m.put("grantedBy", "@RequireSuperAdmin");
        return Result.ok(m);
    }

    /** 调用 @TenantScoped mapper,证明 SQL 自动注入 WHERE 生效 */
    @GetMapping("/tenant-query")
    public Result<List<Map<String, Object>>> tenantQuery() {
        return Result.ok(testTenantMapper.listAllWorkspaces());
    }

    private Map<String, Object> whoamiPayload() {
        Map<String, Object> m = new HashMap<>();
        m.put("userId", TenantContext.userId());
        m.put("orgId", TenantContext.orgId());
        m.put("workspaceId", TenantContext.workspaceId());
        m.put("role", TenantContext.role());
        m.put("isSuperAdmin", TenantContext.isSuperAdmin());
        return m;
    }
}
