package com.reels.module.settings.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.settings.dto.UpdateWorkspaceSettingsRequest;
import com.reels.module.settings.dto.WorkspaceSettingsDTO;
import com.reels.module.settings.entity.WorkspaceSettingsJson;
import com.reels.module.settings.entity.WorkspaceSettingsRow;
import com.reels.module.settings.dto.RolePermissionMatrixDTO;
import com.reels.module.settings.mapper.WorkspaceSettingsMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkspaceSettingsService {

    private final WorkspaceSettingsMapper mapper;
    private final ObjectMapper objectMapper;
    private final com.reels.common.tenant.RolePermissionMapper rolePermissionMapper;

    public WorkspaceSettingsDTO getCurrent() {
        Long wsId = requireWorkspace();
        WorkspaceSettingsRow row = mapper.findByIdForSettings(wsId);
        if (row == null) {
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();  // 404002
        }
        return toDTO(row);
    }

    @Transactional
    public WorkspaceSettingsDTO update(UpdateWorkspaceSettingsRequest req) {
        Long wsId = requireWorkspace();
        Long orgId = requireOrg();

        WorkspaceSettingsRow existing = mapper.findByIdForSettings(wsId);
        if (existing == null) {
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();
        }

        // 保留 existing 里的 aiModel 子节点,避免工作区保存时覆盖 AI 模型设置
        WorkspaceSettingsJson json = parseExistingJson(existing.getSettingsJson());

        WorkspaceSettingsJson.AutoCleanup ac = new WorkspaceSettingsJson.AutoCleanup();
        ac.setEnabled(req.getAutoCleanup().getEnabled());
        ac.setRetentionDays(req.getAutoCleanup().getRetentionDays());
        json.setAutoCleanup(ac);

        String jsonString;
        try {
            jsonString = objectMapper.writeValueAsString(json);
        } catch (JsonProcessingException e) {
            log.error("[settings] failed to serialize workspace settings json", e);
            throw ErrorCode.INTERNAL_ERROR.toException();
        }

        int rows = mapper.updateSettings(wsId, orgId, wsId,
                req.getName(), req.getDescription(), jsonString);
        if (rows == 0) {
            // 理论不应发生(existing 刚查到),双保险
            throw ErrorCode.WORKSPACE_NOT_FOUND.toException();
        }
        return getCurrent();  // 重新查拿最新 updated_at
    }

    private Long requireOrg() {
        Long orgId = TenantContext.orgId();
        if (orgId == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        return orgId;
    }

    private Long requireWorkspace() {
        Long wsId = TenantContext.workspaceId();
        if (wsId == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();  // 403003
        }
        return wsId;
    }

    private WorkspaceSettingsDTO toDTO(WorkspaceSettingsRow row) {
        WorkspaceSettingsJson json;
        try {
            String s = row.getSettingsJson();
            json = (s == null || s.isBlank())
                    ? new WorkspaceSettingsJson()
                    : objectMapper.readValue(s, WorkspaceSettingsJson.class);
        } catch (Exception e) {
            log.warn("[settings] failed to parse settings json, fallback to empty: {}", e.getMessage());
            json = new WorkspaceSettingsJson();
        }

        WorkspaceSettingsDTO dto = new WorkspaceSettingsDTO();
        dto.setWorkspaceId(row.getWorkspaceCode());
        dto.setName(row.getName());
        dto.setDescription(row.getDescription());
        dto.setType(row.getType());
        dto.setAutoCleanup(json.getAutoCleanup());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private WorkspaceSettingsJson parseExistingJson(String s) {
        try {
            return (s == null || s.isBlank())
                    ? new WorkspaceSettingsJson()
                    : objectMapper.readValue(s, WorkspaceSettingsJson.class);
        } catch (Exception e) {
            log.warn("[settings] parse existing json failed, start fresh: {}", e.getMessage());
            return new WorkspaceSettingsJson();
        }
    }

    public RolePermissionMatrixDTO getRolePermissionMatrix() {
        List<String> roles = List.of("org_admin", "creator", "reviewer");

        List<RolePermissionMatrixDTO.PermissionItem> permissions = List.of(
            item("org:manage",        "管理组织设置",           "管理"),
            item("workspace:create",  "创建工作区",             "管理"),
            item("workspace:manage",  "修改工作区设置",         "管理"),
            item("member:manage",     "邀请/移除成员",          "管理"),
            item("role:assign",       "分配角色",               "管理"),
            item("system:settings",   "系统设置",               "管理"),
            item("audit:view",        "审计日志",               "管理"),
            item("library:manage",    "创建/删除素材库与文件夹", "素材库"),
            item("asset:capture",     "采集/URL导入素材",       "素材库"),
            item("asset:upload",      "上传素材",               "素材库"),
            item("asset:delete",      "删除素材",               "素材库"),
            item("ai:use",            "AI解析/生成/拉片分析",   "AI"),
            item("breakdown:annotate","拉片工作台标注爆点",      "AI"),
            item("script:create",     "新建脚本",               "脚本"),
            item("script:edit",       "编辑脚本",               "脚本"),
            item("script:view",       "查看脚本",               "脚本"),
            item("review:submit",     "提交审核请求",           "审核"),
            item("review:script",     "审核脚本",               "审核"),
            item("review:video",      "审核成品",               "审核"),
            item("final:upload",      "上传/提交成品",          "成品"),
            item("analytics:view",    "查看数据看板",           "数据"),
            item("publish:deploy",    "平台分发",               "数据")
        );

        Map<String, List<String>> matrix = new java.util.LinkedHashMap<>();
        for (String role : roles) {
            matrix.put(role, rolePermissionMapper.listPermissionsByRole(role));
        }

        RolePermissionMatrixDTO dto = new RolePermissionMatrixDTO();
        dto.setRoles(roles);
        dto.setPermissions(permissions);
        dto.setMatrix(matrix);
        return dto;
    }

    private RolePermissionMatrixDTO.PermissionItem item(String code, String label, String group) {
        RolePermissionMatrixDTO.PermissionItem p = new RolePermissionMatrixDTO.PermissionItem();
        p.setCode(code);
        p.setLabel(label);
        p.setGroup(group);
        return p;
    }
}
