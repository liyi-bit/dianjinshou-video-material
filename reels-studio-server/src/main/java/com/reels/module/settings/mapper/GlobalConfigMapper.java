package com.reels.module.settings.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface GlobalConfigMapper {

    @Select("SELECT value FROM global_config WHERE key = #{key}")
    String findByKey(@Param("key") String key);

    @Update("INSERT INTO global_config(key, value, updated_at) VALUES(#{key}, #{value}, NOW()) " +
            "ON CONFLICT(key) DO UPDATE SET value = #{value}, updated_at = NOW()")
    void upsert(@Param("key") String key, @Param("value") String value);
}
