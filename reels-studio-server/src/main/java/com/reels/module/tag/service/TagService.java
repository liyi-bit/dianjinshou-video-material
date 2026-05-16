package com.reels.module.tag.service;

import com.reels.common.ErrorCode;
import com.reels.common.tenant.TenantContext;
import com.reels.module.tag.dto.CreateTagRequest;
import com.reels.module.tag.dto.TagPresetDTO;
import com.reels.module.tag.dto.UpdateTagRequest;
import com.reels.module.tag.entity.TagLibrary;
import com.reels.module.tag.entity.TagPreset;
import com.reels.module.tag.mapper.TagPresetMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TagService {

    private final TagPresetMapper tagPresetMapper;

    /**
     * 获取或自动创建当前工作区的默认标签库。
     * 设计:每个 workspace 至少有一个标签库;首次访问时 lazy-create。
     */
    private TagLibrary ensureDefaultLibrary() {
        TagLibrary lib = tagPresetMapper.findDefaultLibrary();
        if (lib != null) return lib;
        lib = new TagLibrary();
        lib.setOrgId(TenantContext.orgId());
        lib.setWorkspaceId(TenantContext.workspaceId());
        lib.setName("默认标签库");
        lib.setDescription("工作区自动创建的标签库");
        lib.setCreatedBy(TenantContext.userId());
        tagPresetMapper.insertLibrary(lib);
        return lib;
    }

    /** 列出当前工作区所有预设标签(按 category 分组) */
    public Map<String, List<TagPresetDTO>> listGrouped() {
        TagLibrary lib = ensureDefaultLibrary();
        List<TagPreset> presets = tagPresetMapper.listByLibrary(lib.getId());
        return presets.stream()
                .map(TagPresetDTO::from)
                .collect(Collectors.groupingBy(
                        t -> t.getCategory() != null ? t.getCategory() : "未分类"
                ));
    }

    /** 列出全部预设标签(平铺) */
    public List<TagPresetDTO> listAll() {
        TagLibrary lib = ensureDefaultLibrary();
        return tagPresetMapper.listByLibrary(lib.getId()).stream()
                .map(TagPresetDTO::from)
                .toList();
    }

    /** 创建预设标签 */
    public TagPresetDTO create(CreateTagRequest req) {
        if (req.getName() == null || req.getName().isBlank()) {
            throw ErrorCode.INVALID_PARAM.toException();
        }
        String name = req.getName().trim();
        TagLibrary lib = ensureDefaultLibrary();

        // 重名校验
        if (tagPresetMapper.findIdByLibraryAndName(lib.getId(), name) != null) {
            throw ErrorCode.TAG_PRESET_DUPLICATE.toException();
        }

        TagPreset preset = new TagPreset();
        preset.setTagLibraryId(lib.getId());
        preset.setOrgId(TenantContext.orgId());
        preset.setWorkspaceId(TenantContext.workspaceId());
        preset.setName(name);
        preset.setCategory(req.getCategory() != null ? req.getCategory().trim() : null);
        preset.setColor(req.getColor());
        preset.setSortOrder(0);
        tagPresetMapper.insert(preset);

        return TagPresetDTO.from(preset);
    }

    /** 更新预设标签 */
    public TagPresetDTO update(Long id, UpdateTagRequest req) {
        TagPreset existing = tagPresetMapper.findById(id);
        if (existing == null) {
            throw ErrorCode.TAG_PRESET_NOT_FOUND.toException();
        }
        // 如果改名,校验新名字不重复
        if (req.getName() != null && !req.getName().isBlank() && !req.getName().trim().equals(existing.getName())) {
            if (tagPresetMapper.findIdByLibraryAndName(existing.getTagLibraryId(), req.getName().trim()) != null) {
                throw ErrorCode.TAG_PRESET_DUPLICATE.toException();
            }
        }
        TagPreset upd = new TagPreset();
        upd.setId(id);
        upd.setName(req.getName() != null ? req.getName().trim() : null);
        upd.setCategory(req.getCategory());
        upd.setColor(req.getColor());
        upd.setSortOrder(req.getSortOrder());
        tagPresetMapper.update(upd);

        return TagPresetDTO.from(tagPresetMapper.findById(id));
    }

    /** 删除预设标签 */
    public void delete(Long id) {
        TagPreset existing = tagPresetMapper.findById(id);
        if (existing == null) {
            throw ErrorCode.TAG_PRESET_NOT_FOUND.toException();
        }
        tagPresetMapper.delete(id);
    }

    /** 增加使用计数(打标签时调用) */
    public void incrementUsage(String tagName, int delta) {
        TagLibrary lib = ensureDefaultLibrary();
        tagPresetMapper.addUsageCount(lib.getId(), tagName, delta);
    }
}
