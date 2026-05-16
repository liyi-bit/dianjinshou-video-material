package com.reels.module.script.mapper;

import com.reels.module.script.entity.ScriptVersionRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * M2-002 script_version mapper · 无 @TenantScoped。
 *
 * 租户隔离间接实现:service 层先调 ScriptMapper.findById(@TenantScoped) 得
 * script.id,然后用 script.id 查 version,跨租户脚本无法被 load 到,即无法
 * 到达此 mapper。
 */
@Mapper
public interface ScriptVersionMapper {

    @Select("SELECT v.id, v.script_ref_id, v.version, v.title, " +
            "       v.shots_json::text AS shots_json, " +
            "       v.shot_count, v.word_count, v.total_duration, " +
            "       v.source, v.note, v.created_by, v.created_at, " +
            "       ua.display_name AS created_by_name " +
            "  FROM script_version v " +
            "  LEFT JOIN user_account ua ON ua.id = v.created_by " +
            " WHERE v.script_ref_id = #{scriptRefId} " +
            " ORDER BY v.created_at DESC")
    List<ScriptVersionRow> listByScriptRefId(@Param("scriptRefId") Long scriptRefId);

    /** M2-005 · 单条版本详情(含 shots_json)· 租户隔离由 service 层保证 */
    @Select("SELECT v.id, v.script_ref_id, v.version, v.title, " +
            "       v.shots_json::text AS shots_json, " +
            "       v.shot_count, v.word_count, v.total_duration, " +
            "       v.source, v.note, v.created_by, v.created_at, " +
            "       ua.display_name AS created_by_name " +
            "  FROM script_version v " +
            "  LEFT JOIN user_account ua ON ua.id = v.created_by " +
            " WHERE v.id = #{id} AND v.script_ref_id = #{scriptRefId}")
    ScriptVersionRow findByIdAndScriptRefId(@Param("id") Long id,
                                            @Param("scriptRefId") Long scriptRefId);

    /** 去重校验 · UNIQUE(script_ref_id, version) · 非零返回即已存在 */
    @Select("SELECT COUNT(*) FROM script_version " +
            " WHERE script_ref_id = #{scriptRefId} AND version = #{version}")
    int countByScriptRefIdAndVersion(@Param("scriptRefId") Long scriptRefId,
                                     @Param("version") String version);

    @Insert("INSERT INTO script_version " +
            "  (script_ref_id, version, title, shots_json, shot_count, " +
            "   word_count, total_duration, source, note, created_by) " +
            "VALUES (#{scriptRefId}, #{version}, #{title}, #{shotsJson}::jsonb, " +
            "        #{shotCount}, #{wordCount}, #{totalDuration}, " +
            "        #{source}, #{note,jdbcType=VARCHAR}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ScriptVersionRow row);
}
