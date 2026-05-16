package com.reels.module.folder.service;

import com.reels.common.CodeGenerator;
import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.folder.dto.CreateFolderRequest;
import com.reels.module.folder.dto.FolderDTO;
import com.reels.module.folder.dto.FolderTreeNodeDTO;
import com.reels.module.folder.dto.UpdateFolderRequest;
import com.reels.module.folder.entity.Folder;
import com.reels.module.folder.mapper.FolderMapper;
import com.reels.module.library.entity.Library;
import com.reels.module.library.mapper.LibraryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class FolderService {

    private final FolderMapper folderMapper;
    private final LibraryMapper libraryMapper;

    public List<FolderTreeNodeDTO> tree(Long libraryId) {
        requireWorkspace();
        // 先校验 library 归属当前租户,再查树
        Library lib = libraryMapper.findById(libraryId);
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        return folderMapper.treeOf(libraryId).stream()
                .map(FolderTreeNodeDTO::from)
                .toList();
    }

    @Transactional
    public FolderDTO create(CreateFolderRequest req) {
        requireWorkspace();
        // 校验 library
        Library lib = libraryMapper.findById(req.getLibraryId());
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }

        String parentPath = "/";
        if (req.getParentId() != null) {
            Folder parent = folderMapper.findById(req.getParentId());
            if (parent == null || !parent.getLibraryId().equals(req.getLibraryId())) {
                throw ErrorCode.FOLDER_NOT_FOUND.toException();
            }
            parentPath = parent.getPath();
        }

        Folder f = new Folder();
        f.setFolderId(CodeGenerator.next("FD"));
        f.setOrgId(TenantContext.orgId());
        f.setWorkspaceId(TenantContext.workspaceId());
        f.setLibraryId(req.getLibraryId());
        f.setParentId(req.getParentId());
        f.setName(req.getName());
        f.setPath(buildPath(parentPath, req.getName()));
        f.setSortOrder(0);
        f.setCreatedBy(TenantContext.userId());
        folderMapper.insert(f);

        Folder full = folderMapper.findById(f.getId());
        return FolderDTO.from(full);
    }

    @Transactional
    public FolderDTO update(Long id, UpdateFolderRequest req) {
        requireWorkspace();
        Folder existing = folderMapper.findById(id);
        if (existing == null) {
            throw ErrorCode.FOLDER_NOT_FOUND.toException();
        }

        // 处理移动:重算 path
        String newPath = existing.getPath();
        Long newParentId = existing.getParentId();
        if (req.getParentId() != null) {
            if (req.getParentId() == 0L) {
                newParentId = null;
                newPath = buildPath("/", req.getName() == null ? existing.getName() : req.getName());
            } else {
                Folder parent = folderMapper.findById(req.getParentId());
                if (parent == null || !parent.getLibraryId().equals(existing.getLibraryId())) {
                    throw ErrorCode.FOLDER_NOT_FOUND.toException();
                }
                if (req.getParentId().equals(id)) {
                    throw ErrorCode.INVALID_PARAM.toException();
                }
                newParentId = req.getParentId();
                newPath = buildPath(parent.getPath(),
                        req.getName() == null ? existing.getName() : req.getName());
            }
        } else if (req.getName() != null && !req.getName().equals(existing.getName())) {
            // 仅改名,path 的最后一段也改
            int slash = existing.getPath().lastIndexOf('/');
            String base = slash <= 0 ? "/" : existing.getPath().substring(0, slash);
            newPath = buildPath(base.isEmpty() ? "/" : base, req.getName());
        }

        Folder patch = new Folder();
        patch.setId(id);
        patch.setName(req.getName());
        patch.setParentId(newParentId);
        patch.setPath(newPath);
        patch.setSortOrder(req.getSortOrder());
        folderMapper.updatePartial(patch);

        Folder full = folderMapper.findById(id);
        return FolderDTO.from(full);
    }

    /**
     * 软删:子树必须为空(无 asset 且无子文件夹),否则抛 FOLDER_NOT_EMPTY。
     */
    @Transactional
    public void delete(Long id) {
        requireWorkspace();
        Folder existing = folderMapper.findById(id);
        if (existing == null) {
            throw ErrorCode.FOLDER_NOT_FOUND.toException();
        }
        int assetCount = folderMapper.countAssetsInSubtree(
                existing.getLibraryId(), existing.getPath());
        int subCount = folderMapper.countSubFolders(
                existing.getLibraryId(), existing.getPath());
        if (assetCount > 0 || subCount > 0) {
            throw ErrorCode.FOLDER_NOT_EMPTY.toException();
        }
        folderMapper.softDelete(id);
        log.info("[folder] soft-deleted empty id={} path={}", id, existing.getPath());
    }

    /**
     * 批量移动素材到目标文件夹(targetFolderId=null 表示移到根)。
     */
    @Transactional
    public int moveAssets(java.util.List<Long> assetIds, Long targetFolderId, Long libraryId) {
        requireWorkspace();
        if (assetIds == null || assetIds.isEmpty()) {
            return 0;
        }
        Library lib = libraryMapper.findById(libraryId);
        if (lib == null) {
            throw ErrorCode.LIBRARY_NOT_FOUND.toException();
        }
        if (targetFolderId != null) {
            Folder target = folderMapper.findById(targetFolderId);
            if (target == null || !target.getLibraryId().equals(libraryId)) {
                throw ErrorCode.FOLDER_NOT_FOUND.toException();
            }
        }
        int moved = folderMapper.moveAssetsToFolder(assetIds, targetFolderId, libraryId);
        log.info("[folder] moved {} assets to folderId={} libraryId={}",
                moved, targetFolderId, libraryId);
        return moved;
    }

    private String buildPath(String parentPath, String name) {
        if (parentPath == null || parentPath.isEmpty() || "/".equals(parentPath)) {
            return "/" + name;
        }
        return parentPath + "/" + name;
    }

    private void requireWorkspace() {
        if (TenantContext.orgId() == null || TenantContext.workspaceId() == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
    }
}
