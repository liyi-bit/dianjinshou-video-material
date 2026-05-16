package com.reels.module.folder.mapper;

import com.reels.common.tenant.TenantScoped;
import com.reels.module.folder.entity.Folder;
import com.reels.module.folder.entity.FolderTreeView;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface FolderMapper {

    @TenantScoped(table = "folder", force = true)
    @Select("""
            SELECT folder.id            AS id,
                   folder.folder_id     AS folderId,
                   folder.org_id        AS orgId,
                   folder.workspace_id  AS workspaceId,
                   folder.library_id    AS libraryId,
                   folder.parent_id     AS parentId,
                   folder.name          AS name,
                   folder.path          AS path,
                   folder.sort_order    AS sortOrder,
                   folder.is_deleted    AS isDeleted,
                   folder.created_by    AS createdBy,
                   folder.created_at    AS createdAt,
                   folder.updated_at    AS updatedAt
              FROM folder
             WHERE folder.id = #{id}
               AND folder.is_deleted = FALSE
            """)
    Folder findById(@Param("id") Long id);

    @Insert("""
            INSERT INTO folder
                (folder_id, org_id, workspace_id, library_id, parent_id,
                 name, path, sort_order, created_by)
            VALUES
                (#{folderId}, #{orgId}, #{workspaceId}, #{libraryId}, #{parentId},
                 #{name}, #{path}, #{sortOrder}, #{createdBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(Folder folder);

    @Update("""
            UPDATE folder SET
                name       = COALESCE(#{name}, name),
                parent_id  = #{parentId},
                path       = COALESCE(#{path}, path),
                sort_order = COALESCE(#{sortOrder}, sort_order),
                updated_at = NOW()
             WHERE id = #{id}
               AND is_deleted = FALSE
            """)
    int updatePartial(Folder folder);

    @Update("UPDATE folder SET is_deleted = TRUE, updated_at = NOW() WHERE id = #{id}")
    int softDelete(@Param("id") Long id);

    /**
     * 递归软删子文件夹。PG WITH RECURSIVE 路径匹配:
     * path LIKE parentPath || '%'。调用前 Service 层已经校验租户。
     */
    @Update("""
            UPDATE folder
               SET is_deleted = TRUE, updated_at = NOW()
             WHERE library_id = #{libraryId}
               AND (path = #{parentPath} OR path LIKE CONCAT(#{parentPath}, '/%'))
            """)
    int cascadeSoftDeleteByPath(@Param("libraryId") Long libraryId,
                                @Param("parentPath") String parentPath);

    /**
     * 断开该文件夹(含所有子孙)下 asset 的主 folder_id 链接,asset 不跟着删。
     */
    @Update("""
            UPDATE asset
               SET folder_id = NULL, updated_at = NOW()
             WHERE library_id = #{libraryId}
               AND folder_id IN (
                   SELECT id FROM folder
                    WHERE library_id = #{libraryId}
                      AND (path = #{parentPath} OR path LIKE CONCAT(#{parentPath}, '/%'))
               )
            """)
    int detachAssetsFromFolderTree(@Param("libraryId") Long libraryId,
                                   @Param("parentPath") String parentPath);

    /**
     * 统计指定文件夹子树(含自身)内的 asset 数量,用于删除前非空校验。
     */
    @Select("""
            SELECT COUNT(*) FROM asset
             WHERE library_id = #{libraryId}
               AND is_deleted = FALSE
               AND folder_id IN (
                   SELECT id FROM folder
                    WHERE library_id = #{libraryId}
                      AND is_deleted = FALSE
                      AND (path = #{parentPath} OR path LIKE CONCAT(#{parentPath}, '/%'))
               )
            """)
    int countAssetsInSubtree(@Param("libraryId") Long libraryId,
                             @Param("parentPath") String parentPath);

    /**
     * 统计指定文件夹的严格子孙文件夹数量(不含自身)。
     */
    @Select("""
            SELECT COUNT(*) FROM folder
             WHERE library_id = #{libraryId}
               AND is_deleted = FALSE
               AND path LIKE CONCAT(#{parentPath}, '/%')
            """)
    int countSubFolders(@Param("libraryId") Long libraryId,
                        @Param("parentPath") String parentPath);

    /**
     * 批量把 asset.folder_id 改成目标文件夹(null 表示移到根)。
     * 用 #{libraryId} 限定,防止跨库误更新。
     */
    @Update("""
            <script>
            UPDATE asset
               SET folder_id = #{targetFolderId},
                   updated_at = NOW()
             WHERE library_id = #{libraryId}
               AND is_deleted = FALSE
               AND id IN
               <foreach collection='assetIds' item='id' open='(' separator=',' close=')'>
                   #{id}
               </foreach>
            </script>
            """)
    int moveAssetsToFolder(@Param("assetIds") java.util.List<Long> assetIds,
                           @Param("targetFolderId") Long targetFolderId,
                           @Param("libraryId") Long libraryId);

    /**
     * 文件夹树 + 每个节点的素材数量。
     * asset 只算 is_deleted=FALSE 且 folder_id = folder.id 的(不展开 asset_folder_rels,
     * 多对多会在 M2 做)。
     * 走 TenantScoped(table="folder"),TenantSqlRewriter 会给最外层 folder 追加双字段。
     */
    @TenantScoped(table = "folder", force = true)
    @Select("""
            SELECT folder.id         AS id,
                   folder.folder_id  AS folderId,
                   folder.parent_id  AS parentId,
                   folder.name       AS name,
                   folder.path       AS path,
                   folder.sort_order AS sortOrder,
                   COALESCE((SELECT COUNT(*) FROM asset a
                              WHERE a.folder_id = folder.id
                                AND a.is_deleted = FALSE), 0) AS assetCount
              FROM folder
             WHERE folder.library_id = #{libraryId}
               AND folder.is_deleted = FALSE
             ORDER BY folder.path, folder.sort_order
            """)
    List<FolderTreeView> treeOf(@Param("libraryId") Long libraryId);
}
