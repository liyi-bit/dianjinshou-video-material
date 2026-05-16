package com.reels.module.asset.mapper;

import com.reels.module.asset.entity.Asset;
import com.reels.module.asset.upload.dto.DuplicateAssetRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * asset 表的写入路径(TASK-M1-008 上传/URL 导入)。
 * SELECT 路径在 {@link AssetMapper},走 TenantScoped;
 * INSERT 不被 TenantSqlRewriter 改写,所以 Service 层必须把 org_id/workspace_id
 * 从 TenantContext 填好再交给本 Mapper。
 */
@Mapper
public interface AssetWriteMapper {

    @Insert("""
            INSERT INTO asset (
                asset_id, org_id, workspace_id, library_id, folder_id,
                title, description,
                file_name, file_md5, file_size, format, duration,
                width, height, resolution, storage_url, thumbnail_url,
                rating, tags,
                analysis_status, review_status,
                source_type, source_url, direct_url,
                like_count, comment_count, share_count, favorite_count, play_count,
                author_name, author_id, author_avatar_url, published_at,
                created_by
            ) VALUES (
                #{assetId}, #{orgId}, #{workspaceId}, #{libraryId}, #{folderId},
                #{title}, #{description},
                #{fileName}, #{fileMd5}, #{fileSize}, #{format}, #{duration},
                #{width}, #{height}, #{resolution}, #{storageUrl}, #{thumbnailUrl},
                COALESCE(#{rating}, 0), COALESCE(#{tags,jdbcType=ARRAY,typeHandler=com.reels.common.typehandler.StringArrayTypeHandler}, ARRAY[]::TEXT[]),
                COALESCE(#{analysisStatus}, 'not_parsed'), COALESCE(#{reviewStatus}, 'not_analyzed'),
                #{sourceType}, #{sourceUrl}, #{directUrl},
                COALESCE(#{likeCount}, 0), COALESCE(#{commentCount}, 0), COALESCE(#{shareCount}, 0),
                COALESCE(#{favoriteCount}, 0), COALESCE(#{playCount}, 0),
                #{authorName}, #{authorId}, #{authorAvatarUrl}, #{publishedAt},
                #{createdBy}
            )
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(Asset asset);

    /**
     * M1-012 Worker 路径的素材加载。Worker 已通过 ai_parse_task 的 org_id/workspace_id
     * 建立 TenantContext,再按 id 反查 asset 时无需再过一次 TenantSqlRewriter(本接口
     * 不带 @TenantScoped)。调用方必须保证 assetId 来自同租户的 task 行。
     */
    @org.apache.ibatis.annotations.Select("""
            SELECT id, asset_id, org_id, workspace_id, library_id, folder_id,
                   title, description, notes,
                   file_name, file_md5, file_size, format, duration,
                   width, height, resolution, storage_url, thumbnail_url,
                   rating, tags,
                   analysis_status, review_status,
                   source_type, source_url, direct_url,
                   like_count, comment_count, share_count, favorite_count, play_count,
                   author_name, author_id, author_avatar_url, published_at,
                   is_deleted,
                   created_by, created_at, updated_at
              FROM asset
             WHERE id = #{assetId}
            """)
    @org.apache.ibatis.annotations.Results({
            @org.apache.ibatis.annotations.Result(column = "tags", property = "tags",
                    typeHandler = com.reels.common.typehandler.StringArrayTypeHandler.class)
    })
    Asset findForAi(@Param("assetId") Long assetId);

    /**
     * M1-012:P0 管线完成后写入宽/高/时长/缩略图 URL + codec + analysis_level=P0。
     * 传 null 表示不改该列(COALESCE 保留旧值)。
     * V8 起新增 video_codec / audio_codec 双列(ffprobe 已在 ProbeResult 拿到)。
     */
    @Update("""
            UPDATE asset
               SET duration       = COALESCE(#{duration}, duration),
                   width          = COALESCE(#{width}, width),
                   height         = COALESCE(#{height}, height),
                   resolution     = COALESCE(#{resolution}, resolution),
                   thumbnail_url  = COALESCE(#{thumbnailUrl}, thumbnail_url),
                   video_codec    = COALESCE(#{videoCodec}, video_codec),
                   audio_codec    = COALESCE(#{audioCodec}, audio_codec),
                   analysis_level = COALESCE(#{analysisLevel}, analysis_level),
                   updated_at     = NOW()
             WHERE id = #{assetId}
            """)
    int updateProbeResult(@Param("assetId") Long assetId,
                          @Param("duration") Integer duration,
                          @Param("width") Integer width,
                          @Param("height") Integer height,
                          @Param("resolution") String resolution,
                          @Param("thumbnailUrl") String thumbnailUrl,
                          @Param("videoCodec") String videoCodec,
                          @Param("audioCodec") String audioCodec,
                          @Param("analysisLevel") String analysisLevel);

    /**
     * M1-012 / V28 · P1 管线完成后只写 srt_content。
     *
     * <p><b>历史 Bug 修复</b>:旧实现会把 {@code analysis_level} 盖写为 'P1',
     * 导致 P2 已完成后再跑 P1 会把级别降级,使 {@code AssetQueryService.getDetail}
     * 里原先的 {@code "P2".equals(analysisLevel)} 守卫失效,前端视觉卡片"凭空消失"
     * (实际 ai_analysis_result 的 P2 行还在,只是被读路径藏起来)。</p>
     *
     * <p>现在 P1/P2 完全解耦:P1 只动 {@code srt_content} + {@code transcript_status}(V28 独立字段),
     * P2 只动 {@code vision_*} 和 {@code analysis_level / analysis_status}。</p>
     */
    @Update("""
            UPDATE asset
               SET srt_content = #{srtContent},
                   updated_at  = NOW()
             WHERE id = #{assetId}
            """)
    int updateWhisperResult(@Param("assetId") Long assetId,
                            @Param("srtContent") String srtContent);

    /**
     * M1-012:P2 管线完成后写入视觉标签 + analysis_level=P2。
     * tags 为追加语义(UNION),不覆盖。
     */
    @Update("""
            UPDATE asset
               SET analysis_level = #{analysisLevel},
                   analysis_status = 'done',
                   updated_at      = NOW()
             WHERE id = #{assetId}
            """)
    int updateAnalysisLevel(@Param("assetId") Long assetId,
                            @Param("analysisLevel") String analysisLevel);

    /**
     * 通用状态更新(pending/running/done/failed)。
     */
    @Update("""
            UPDATE asset
               SET analysis_status = #{status},
                   updated_at      = NOW()
             WHERE id = #{assetId}
            """)
    int updateAnalysisStatus(@Param("assetId") Long assetId,
                             @Param("status") String status);

    /**
     * 口播稿(P1) 独立状态更新。与 analysis_status 解耦，不影响列表页"已解析"徽章。
     */
    @Update("""
            UPDATE asset
               SET transcript_status = #{status},
                   updated_at        = NOW()
             WHERE id = #{assetId}
            """)
    int updateTranscriptStatus(@Param("assetId") Long assetId,
                               @Param("status") String status);

    /**
     * V29 · 快捷筛选四状态互斥:用户在素材库右键切换 review_status。
     * 允许值由 Service 层校验(untagged/not_analyzed/analyzed/highlight)。
     * 调用前必须先用 {@link AssetMapper#findIdInTenant(Long)} 做租户校验,本语句不带改写。
     */
    @Update("""
            UPDATE asset
               SET review_status = #{status},
                   updated_at    = NOW()
             WHERE id = #{assetId}
            """)
    int updateReviewStatus(@Param("assetId") Long assetId,
                           @Param("status") String status);

    @Update("""
            UPDATE asset SET file_size = #{fileSize}, updated_at = NOW()
             WHERE id = #{assetId}
            """)
    int updateFileSize(@Param("assetId") Long assetId, @Param("fileSize") long fileSize);

    @Update("""
            UPDATE asset SET storage_url = #{storageUrl}, updated_at = NOW()
             WHERE id = #{assetId}
            """)
    int updateStorageUrl(@Param("assetId") Long assetId, @Param("storageUrl") String storageUrl);

    /**
     * 上传查重:同 workspace 内按 file_md5 查找已有素材,返回库名和文件夹路径。
     */
    @Select("""
            SELECT a.id, a.asset_id, a.title, a.file_name,
                   a.library_id, a.folder_id,
                   l.name       AS library_name,
                   f.path       AS folder_path
              FROM asset a
              LEFT JOIN library l ON l.id = a.library_id
              LEFT JOIN folder  f ON f.id = a.folder_id
             WHERE a.file_md5 = #{fileMd5}
               AND a.workspace_id = #{workspaceId}
               AND a.is_deleted = FALSE
             LIMIT 1
            """)
    DuplicateAssetRow findByMd5InWorkspace(@Param("fileMd5") String fileMd5,
                                           @Param("workspaceId") Long workspaceId);

    /**
     * 创建素材副本:在同一 library / folder 下基于源行复制一份。
     * <p>策略:
     * <ul>
     *   <li>共享同一份对象存储二进制(file_md5/storage_url/thumbnail_url 复用),零拷贝</li>
     *   <li>asset_id 重新生成,title 由 Service 加 "(副本)" 后缀</li>
     *   <li>analysis_status / analysis_level / srt_content / vision_* 统统重置,
     *       让副本作为一条全新的素材独立走 AI 解析流程</li>
     *   <li>review_status 重置为 not_analyzed,人工拉片状态独立</li>
     *   <li>social metrics / 作者元数据 / publish 时间保留,因为代表的是原始来源</li>
     *   <li>tags 保留</li>
     *   <li>created_by 改为当前操作人,created_at/updated_at 走默认 NOW()</li>
     * </ul>
     * 调用方必须先 findIdInTenant 校验源 id 是否在当前租户。
     */
    @Insert("""
            INSERT INTO asset (
                asset_id, org_id, workspace_id, library_id, folder_id,
                title, description, notes,
                file_name, file_md5, file_size, format, duration,
                width, height, resolution, storage_url, thumbnail_url, direct_url,
                video_codec, audio_codec,
                rating, tags,
                analysis_status, analysis_level, review_status,
                source_type, source_url,
                like_count, comment_count, share_count, favorite_count, play_count,
                author_name, author_id, author_avatar_url, published_at,
                is_deleted, created_by
            )
            SELECT
                #{newAssetId}, org_id, workspace_id, library_id, folder_id,
                #{newTitle}, description, notes,
                file_name, file_md5, file_size, format, duration,
                width, height, resolution, storage_url, thumbnail_url, direct_url,
                video_codec, audio_codec,
                rating, tags,
                'not_parsed', NULL, 'not_analyzed',
                source_type, source_url,
                like_count, comment_count, share_count, favorite_count, play_count,
                author_name, author_id, author_avatar_url, published_at,
                FALSE, #{createdBy}
              FROM asset
             WHERE id = #{srcId} AND is_deleted = FALSE
            """)
    int duplicateAsset(@Param("srcId") Long srcId,
                       @Param("newAssetId") String newAssetId,
                       @Param("newTitle") String newTitle,
                       @Param("createdBy") Long createdBy);

    /** 通过 asset_id(业务唯一编号)反查主键 id,用于 duplicate 后取新行 id */
    @Select("SELECT id FROM asset WHERE asset_id = #{assetCode}")
    Long findIdByAssetCode(@Param("assetCode") String assetCode);

    /** 复制源素材的 asset_folder_rels(多文件夹关联) */
    @Insert("""
            INSERT INTO asset_folder_rels (asset_id, folder_id)
            SELECT #{newId}, folder_id FROM asset_folder_rels WHERE asset_id = #{srcId}
            ON CONFLICT DO NOTHING
            """)
    int copyFolderRels(@Param("srcId") Long srcId, @Param("newId") Long newId);

    /**
     * 启动时清理：重置所有 analysis_status=analyzing → not_parsed。
     * 服务重启时 analyzing 状态必然未完成，系统级，不走租户过滤。
     */
    @Update("""
            UPDATE asset
               SET analysis_status = 'not_parsed',
                   updated_at      = NOW()
             WHERE analysis_status = 'analyzing'
               AND is_deleted = FALSE
            """)
    int resetAnalyzingToNotParsed();

    /**
     * 启动时清理：重置所有 transcript_status=analyzing → not_parsed。
     */
    @Update("""
            UPDATE asset
               SET transcript_status = 'not_parsed',
                   updated_at        = NOW()
             WHERE transcript_status = 'analyzing'
               AND is_deleted = FALSE
            """)
    int resetTranscriptAnalyzingToNotParsed();

    /**
     * 定时清理：重置 pending/analyzing 且超过 N 小时未更新的 analysis_status → not_parsed。
     */
    @Update("""
            UPDATE asset
               SET analysis_status = 'not_parsed',
                   updated_at      = NOW()
             WHERE analysis_status IN ('pending', 'analyzing')
               AND updated_at < NOW() - (#{hours} || ' hours')::INTERVAL
               AND is_deleted = FALSE
            """)
    int resetStaleAnalysisStatusToNotParsed(@Param("hours") int hours);

    /**
     * 定时清理：重置 pending/analyzing 且超过 N 小时未更新的 transcript_status → not_parsed。
     */
    @Update("""
            UPDATE asset
               SET transcript_status = 'not_parsed',
                   updated_at        = NOW()
             WHERE transcript_status IN ('pending', 'analyzing')
               AND updated_at < NOW() - (#{hours} || ' hours')::INTERVAL
               AND is_deleted = FALSE
            """)
    int resetStaleTranscriptStatusToNotParsed(@Param("hours") int hours);
}
