package com.reels.module.folder.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.folder.dto.CreateFolderRequest;
import com.reels.module.folder.dto.FolderDTO;
import com.reels.module.folder.dto.FolderTreeNodeDTO;
import com.reels.module.folder.dto.MoveAssetsRequest;
import com.reels.module.folder.dto.UpdateFolderRequest;
import com.reels.module.folder.service.FolderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;

    @GetMapping("/tree")
    public Result<List<FolderTreeNodeDTO>> tree(@RequestParam Long libraryId) {
        return Result.ok(folderService.tree(libraryId));
    }

    @PostMapping
    @RequirePermission("folder:manage")
    public Result<FolderDTO> create(@Valid @RequestBody CreateFolderRequest req) {
        return Result.ok(folderService.create(req));
    }

    @PutMapping("/{id}")
    @RequirePermission("folder:manage")
    public Result<FolderDTO> update(@PathVariable Long id,
                                    @Valid @RequestBody UpdateFolderRequest req) {
        return Result.ok(folderService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("folder:manage")
    public Result<Void> delete(@PathVariable Long id) {
        folderService.delete(id);
        return Result.ok();
    }

    @PostMapping("/move-assets")
    @RequirePermission("library:manage")
    public Result<Integer> moveAssets(@Valid @RequestBody MoveAssetsRequest req) {
        int moved = folderService.moveAssets(
                req.getAssetIds(), req.getTargetFolderId(), req.getLibraryId());
        return Result.ok(moved);
    }
}
