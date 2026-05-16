package com.reels.module.library.service;

import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.library.dto.CreateLibraryRequest;
import com.reels.module.library.dto.LibraryDTO;
import com.reels.module.library.dto.LibraryStatsDTO;
import com.reels.module.library.dto.UpdateLibraryRequest;
import com.reels.module.library.entity.Library;
import com.reels.module.library.entity.LibraryStatsView;
import com.reels.module.library.mapper.LibraryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class LibraryService {

    private static final Set<String> ACCESS_TYPES = Set.of("team", "group", "private");

    private final LibraryMapper libraryMapper;

    public List<LibraryDTO> listCurrent() {
        requireWorkspace();
        return libraryMapper.listCurrent().stream().map(LibraryDTO::from).toList();
    }

    public LibraryDTO getById(Long id) {
        requireWorkspace();
        Library lib = libraryMapper.findById(id);
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        return LibraryDTO.from(lib);
    }

    public LibraryStatsDTO statsOf(Long id) {
        // 先 findById 走 TenantSqlRewriter 确认租户归属
        requireWorkspace();
        Library lib = libraryMapper.findById(id);
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        LibraryStatsView v = libraryMapper.statsOf(id);
        return LibraryStatsDTO.from(v);
    }

    @Transactional
    public LibraryDTO create(CreateLibraryRequest req) {
        requireWorkspace();
        String accessType = req.getAccessType() == null ? "team" : req.getAccessType();
        if (!ACCESS_TYPES.contains(accessType)) {
            throw ErrorCode.INVALID_PARAM.toException();
        }

        Library lib = new Library();
        lib.setLibraryId(CodeGenerator.next("LIB"));
        lib.setOrgId(TenantContext.orgId());
        lib.setWorkspaceId(TenantContext.workspaceId());
        lib.setName(req.getName());
        lib.setDescription(req.getDescription());
        lib.setTeamGroupId(req.getTeamGroupId());
        lib.setAccessType(accessType);
        lib.setCreatedBy(TenantContext.userId());
        libraryMapper.insert(lib);

        // 重新拉一次以填充 creatorName + createdAt
        Library full = libraryMapper.findById(lib.getId());
        return LibraryDTO.from(full);
    }

    @Transactional
    public LibraryDTO update(Long id, UpdateLibraryRequest req) {
        requireWorkspace();
        Library existing = libraryMapper.findById(id);
        if (existing == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        if (req.getAccessType() != null && !ACCESS_TYPES.contains(req.getAccessType())) {
            throw ErrorCode.INVALID_PARAM.toException();
        }

        Library patch = new Library();
        patch.setId(id);
        patch.setName(req.getName());
        patch.setDescription(req.getDescription());
        patch.setTeamGroupId(req.getTeamGroupId());
        patch.setAccessType(req.getAccessType());
        libraryMapper.updatePartial(patch);

        Library full = libraryMapper.findById(id);
        return LibraryDTO.from(full);
    }

    /**
     * 软删 library + 级联软删其下 folder / asset。
     * 注意:findById 走 TenantSqlRewriter 做租户校验,确认归属后才级联。
     */
    @Transactional
    public void delete(Long id) {
        requireWorkspace();
        Library existing = libraryMapper.findById(id);
        if (existing == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        int folderCnt = libraryMapper.cascadeSoftDeleteFolders(id);
        int assetCnt = libraryMapper.cascadeSoftDeleteAssets(id);
        libraryMapper.softDelete(id);
        log.info("[library] soft-deleted id={} cascaded folders={} assets={}",
                id, folderCnt, assetCnt);
    }

    private void requireWorkspace() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            // 场景 A:已登录但未 switch-workspace(D5 前端应跳工作区选择页)
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }
}
