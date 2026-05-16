package com.reels.module.library.controller;

import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.library.dto.CreateLibraryRequest;
import com.reels.module.library.dto.LibraryDTO;
import com.reels.module.library.dto.LibraryStatsDTO;
import com.reels.module.library.dto.UpdateLibraryRequest;
import com.reels.module.library.service.LibraryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/libraries")
@RequiredArgsConstructor
public class LibraryController {

    private final LibraryService libraryService;

    @GetMapping
    public Result<List<LibraryDTO>> list() {
        return Result.ok(libraryService.listCurrent());
    }

    @GetMapping("/{id}")
    public Result<LibraryDTO> get(@PathVariable Long id) {
        return Result.ok(libraryService.getById(id));
    }

    @GetMapping("/{id}/stats")
    public Result<LibraryStatsDTO> stats(@PathVariable Long id) {
        return Result.ok(libraryService.statsOf(id));
    }

    @PostMapping
    @RequirePermission("library:manage")
    public Result<LibraryDTO> create(@Valid @RequestBody CreateLibraryRequest req) {
        return Result.ok(libraryService.create(req));
    }

    @PutMapping("/{id}")
    @RequirePermission("library:manage")
    public Result<LibraryDTO> update(@PathVariable Long id,
                                     @Valid @RequestBody UpdateLibraryRequest req) {
        return Result.ok(libraryService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("library:manage")
    public Result<Void> delete(@PathVariable Long id) {
        libraryService.delete(id);
        return Result.ok();
    }
}
