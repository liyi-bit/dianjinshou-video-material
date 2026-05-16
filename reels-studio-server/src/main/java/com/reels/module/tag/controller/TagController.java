package com.reels.module.tag.controller;

import com.reels.common.Result;
import com.reels.module.tag.dto.CreateTagRequest;
import com.reels.module.tag.dto.TagPresetDTO;
import com.reels.module.tag.dto.UpdateTagRequest;
import com.reels.module.tag.service.TagService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    /** 列出当前工作区所有预设标签(按 category 分组) */
    @GetMapping
    public Result<List<TagPresetDTO>> list() {
        return Result.ok(tagService.listAll());
    }

    /** 列出当前工作区所有预设标签(按 category 分组 Map) */
    @GetMapping("/grouped")
    public Result<Map<String, List<TagPresetDTO>>> listGrouped() {
        return Result.ok(tagService.listGrouped());
    }

    /** 创建预设标签 */
    @PostMapping
    public Result<TagPresetDTO> create(@RequestBody CreateTagRequest req) {
        return Result.ok(tagService.create(req));
    }

    /** 更新预设标签 */
    @PutMapping("/{id}")
    public Result<TagPresetDTO> update(@PathVariable Long id, @RequestBody UpdateTagRequest req) {
        return Result.ok(tagService.update(id, req));
    }

    /** 删除预设标签 */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        tagService.delete(id);
        return Result.ok(null);
    }
}
