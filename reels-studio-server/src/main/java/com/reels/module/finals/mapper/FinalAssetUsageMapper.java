package com.reels.module.finals.mapper;

import com.reels.module.finals.entity.FinalAssetUsageRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * M2-011 final_asset_usage mapper。
 *
 * 不走 @TenantScoped:service 层先 load finals(已做租户校验),再查 usage(间接隔离)。
 */
@Mapper
public interface FinalAssetUsageMapper {

    @Select("SELECT u.id, u.final_id, u.asset_id, u.source, u.created_at, " +
            "       a.asset_id AS asset_code, a.title AS asset_title, " +
            "       a.thumbnail_url, a.duration " +
            "  FROM final_asset_usage u " +
            "  JOIN asset a ON a.id = u.asset_id " +
            " WHERE u.final_id = #{finalId} " +
            " ORDER BY u.created_at ASC")
    List<FinalAssetUsageRow> listByFinalId(@Param("finalId") Long finalId);

    @Insert("INSERT INTO final_asset_usage (final_id, asset_id, source) " +
            "VALUES (#{finalId}, #{assetId}, #{source}) " +
            "ON CONFLICT (final_id, asset_id) DO NOTHING")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FinalAssetUsageRow row);
}
