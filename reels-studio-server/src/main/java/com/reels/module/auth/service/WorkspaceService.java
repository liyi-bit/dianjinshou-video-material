package com.reels.module.auth.service;

import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.module.auth.dto.CreateWorkspaceRequest;
import com.reels.module.auth.dto.WorkspaceDTO;
import com.reels.module.auth.entity.UserWorkspaceView;
import com.reels.module.auth.entity.WorkspaceRow;
import com.reels.module.auth.mapper.UserWorkspaceMapper;
import com.reels.module.auth.mapper.WorkspaceMapper;
import com.reels.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WorkspaceService {

    private final WorkspaceMapper workspaceMapper;
    private final UserWorkspaceMapper userWorkspaceMapper;

    /**
     * 创建工作区。调用时尚无工作区上下文（workspace-select 页），
     * 通过 TenantContext.userId() 查询用户所在 org。
     */
    @Transactional
    public WorkspaceDTO create(CreateWorkspaceRequest req) {
        Long userId = TenantContext.userId();

        // 从现有 workspace membership 推断 orgId（单组织产品）
        List<UserWorkspaceView> views = userWorkspaceMapper.listWorkspacesOfUser(userId);
        if (views.isEmpty()) {
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();
        }
        Long orgId = views.get(0).getOrgId();

        // 同 org 下名称唯一性检查
        String type = (req.getType() != null && req.getType().equals("personal")) ? "personal" : "team";
        if (workspaceMapper.countByOrgAndName(orgId, req.getName()) > 0) {
            throw ErrorCode.WORKSPACE_NAME_DUPLICATE.toException();
        }

        // 插入 workspace
        WorkspaceRow row = new WorkspaceRow();
        row.setWorkspaceCode(CodeGenerator.next("WS"));
        row.setOrgId(orgId);
        row.setName(req.getName());
        row.setDescription(req.getDescription());
        row.setType(type);
        row.setCreatedBy(userId);
        workspaceMapper.insert(row);

        // 创建者自动成为 org_admin（V32 后三角色：org_admin / creator / reviewer）
        workspaceMapper.insertMembership(userId, row.getId(), orgId);

        // 返回更新后的工作区列表中的新条目
        UserWorkspaceView created = userWorkspaceMapper.findMembership(userId, row.getId());
        return WorkspaceDTO.from(created);
    }

    /**
     * 软删除工作区。需在工作区上下文中调用（已通过 @RequirePermission 校验）。
     */
    @Transactional
    public void delete(Long workspaceId) {
        Long orgId = TenantContext.orgId();

        // 防止删除最后一个工作区
        if (workspaceMapper.countActiveByOrg(orgId) <= 1) {
            throw ErrorCode.LAST_WORKSPACE_CANNOT_DELETE.toException();
        }

        int updated = workspaceMapper.softDelete(workspaceId, orgId);
        if (updated == 0) {
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();
        }
    }
}
