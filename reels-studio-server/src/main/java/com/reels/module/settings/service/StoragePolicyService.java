package com.reels.module.settings.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.infrastructure.storage.StorageClientFactory;
import com.reels.module.settings.dto.CreateStoragePolicyRequest;
import com.reels.module.settings.dto.StorageConfigDTO;
import com.reels.module.settings.dto.StorageConfigResponseDTO;
import com.reels.module.settings.dto.StoragePolicyDTO;
import com.reels.module.settings.dto.UpdateStoragePolicyRequest;
import com.reels.module.settings.entity.StoragePolicyRow;
import com.reels.module.settings.mapper.StoragePolicyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class StoragePolicyService {

    private final StoragePolicyMapper mapper;
    private final ObjectMapper objectMapper;
    private final StorageClientFactory storageClientFactory;

    public List<StoragePolicyDTO> list() {
        requireOrg();
        Long wsId = requireWorkspace();
        List<StoragePolicyRow> rows = mapper.listOrgAndWorkspace(wsId);
        return rows.stream().map(this::toDTO).toList();
    }

    @Transactional
    public StoragePolicyDTO create(CreateStoragePolicyRequest req) {
        Long orgId = requireOrg();
        Long currentWs = requireWorkspace();
        Long targetWs = req.getWorkspaceId();

        // scope 校验:非空 workspaceId 必须等于当前 WS(F5 守)
        if (targetWs != null && !targetWs.equals(currentWs)) {
            throw ErrorCode.WORKSPACE_NOT_ACCESSIBLE.toException();  // 403002
        }

        boolean setDefault = Boolean.TRUE.equals(req.getIsDefault());
        Long previousDefaultId = null;
        if (setDefault) {
            // 记录旧默认 id 以便切换后失效缓存,避免上传仍指向旧 client
            StoragePolicyRow prev = mapper.findDefaultForWorkspace(orgId, targetWs);
            previousDefaultId = prev == null ? null : prev.getId();
            mapper.clearDefaultInScope(orgId, targetWs);
        }

        StoragePolicyRow row = new StoragePolicyRow();
        row.setOrgId(orgId);
        row.setWorkspaceId(targetWs);
        row.setName(req.getName());
        row.setType(req.getType());
        row.setConfigJson(serializeConfig(req.getConfig()));
        row.setIsDefault(setDefault);
        row.setCreatedBy(TenantContext.userId());
        mapper.insert(row);

        StoragePolicyRow inserted = mapper.findById(row.getId());
        if (inserted == null) {
            throw ErrorCode.INTERNAL_ERROR.toException();
        }
        if (previousDefaultId != null) {
            storageClientFactory.evict(previousDefaultId);
            log.info("[settings] storage policy default switched: prev={} → new={}", previousDefaultId, inserted.getId());
        }
        return toDTO(inserted);
    }

    @Transactional
    public StoragePolicyDTO update(Long id, UpdateStoragePolicyRequest req) {
        Long orgId = requireOrg();
        Long currentWs = requireWorkspace();

        StoragePolicyRow existing = mapper.findById(id);
        if (existing == null) {
            throw ErrorCode.STORAGE_POLICY_NOT_FOUND.toException();  // 404006
        }
        validateScope(existing, currentWs);

        boolean configChanged = false;
        Long previousDefaultId = null;
        boolean defaultStateChanged = false;

        if (req.getName() != null) {
            existing.setName(req.getName());
        }
        if (req.getConfig() != null) {
            existing.setConfigJson(serializeConfig(req.getConfig()));
            configChanged = true;
        }
        if (req.getIsDefault() != null) {
            boolean targetDefault = req.getIsDefault();
            boolean wasDefault = Boolean.TRUE.equals(existing.getIsDefault());
            if (targetDefault != wasDefault) {
                defaultStateChanged = true;
                if (targetDefault) {
                    // 切换为默认: 记下同 scope 的旧默认 id, 待事务后 evict 让上传立即指向新 client
                    StoragePolicyRow prev = mapper.findDefaultForWorkspace(orgId, existing.getWorkspaceId());
                    previousDefaultId = prev == null ? null : prev.getId();
                    mapper.clearDefaultInScope(orgId, existing.getWorkspaceId());
                }
                // 设 false 允许 (取消默认), 此 scope 后续上传将回落到全局 application.yml 配置
            }
            existing.setIsDefault(targetDefault);
        }

        existing.setOrgId(orgId);  // 兜底 UPDATE WHERE 用
        int rows = mapper.update(existing);
        if (rows == 0) {
            throw ErrorCode.STORAGE_POLICY_NOT_FOUND.toException();
        }

        // 缓存失效: 配置变更或默认切换都会让既有 StorageClient 实例不再准确
        if (configChanged || defaultStateChanged) {
            storageClientFactory.evict(id);
            if (previousDefaultId != null) {
                storageClientFactory.evict(previousDefaultId);
                log.info("[settings] storage policy default switched: prev={} → new={}", previousDefaultId, id);
            } else if (defaultStateChanged && !Boolean.TRUE.equals(existing.getIsDefault())) {
                log.info("[settings] storage policy default cancelled: id={}, scope will fallback to global", id);
            }
        }

        return toDTO(mapper.findById(id));
    }

    @Transactional
    public void delete(Long id) {
        Long orgId = requireOrg();
        Long currentWs = requireWorkspace();

        StoragePolicyRow row = mapper.findById(id);
        if (row == null) {
            throw ErrorCode.STORAGE_POLICY_NOT_FOUND.toException();
        }
        validateScope(row, currentWs);

        if (Boolean.TRUE.equals(row.getIsDefault())) {
            throw ErrorCode.STORAGE_POLICY_IS_DEFAULT.toException();  // 400008
        }

        int rows = mapper.softDelete(id, orgId);
        if (rows == 0) {
            throw ErrorCode.STORAGE_POLICY_NOT_FOUND.toException();
        }
        storageClientFactory.evict(id);
    }

    // ---------- helpers ----------

    private void validateScope(StoragePolicyRow row, Long currentWsId) {
        // workspace 级策略必须属于当前 WS,否则归并到 404006(F5)
        if (row.getWorkspaceId() != null && !row.getWorkspaceId().equals(currentWsId)) {
            throw ErrorCode.STORAGE_POLICY_NOT_FOUND.toException();
        }
        // 组织级(workspaceId == null)允许任意 WS 用户访问
    }

    private String serializeConfig(StorageConfigDTO cfg) {
        try {
            return objectMapper.writeValueAsString(cfg);
        } catch (JsonProcessingException e) {
            log.error("[settings] failed to serialize storage config json", e);
            throw ErrorCode.INTERNAL_ERROR.toException();
        }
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
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        return wsId;
    }

    private StoragePolicyDTO toDTO(StoragePolicyRow row) {
        StoragePolicyDTO dto = new StoragePolicyDTO();
        dto.setId(row.getId());
        dto.setWorkspaceId(row.getWorkspaceId());
        dto.setScope(row.getWorkspaceId() == null ? "org" : "workspace");
        dto.setName(row.getName());
        dto.setType(row.getType());
        dto.setConfig(maskConfig(row.getConfigJson()));
        dto.setIsDefault(Boolean.TRUE.equals(row.getIsDefault()));
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private StorageConfigResponseDTO maskConfig(String configJson) {
        StorageConfigResponseDTO out = new StorageConfigResponseDTO();
        if (configJson == null || configJson.isBlank()) {
            return out;
        }
        StorageConfigDTO raw;
        try {
            raw = objectMapper.readValue(configJson, StorageConfigDTO.class);
        } catch (Exception e) {
            log.warn("[settings] failed to parse storage config json: {}", e.getMessage());
            return out;
        }
        out.setEndpoint(raw.getEndpoint());
        out.setBucket(raw.getBucket());
        out.setRegion(raw.getRegion());
        out.setAccessKey(maskAccessKey(raw.getAccessKey()));
        out.setSecretKey(isNonBlank(raw.getSecretKey()) ? "***" : null);
        return out;
    }

    private static String maskAccessKey(String ak) {
        if (ak == null || ak.isBlank()) return null;
        if (ak.length() <= 4) return "****";
        return ak.substring(0, 4) + "****";
    }

    private static boolean isNonBlank(String s) {
        return s != null && !s.isBlank();
    }
}
