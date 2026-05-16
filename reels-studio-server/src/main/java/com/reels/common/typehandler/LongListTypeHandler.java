package com.reels.common.typehandler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;

import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * PG BIGINT[] ↔ List&lt;Long&gt; 互转。
 * M2-007 review_comment.mentioned_user_ids 用。
 * 注意:@MappedTypes 在 List 上由于泛型擦除不可用,在 Mapper 的 Result
 * 或 column 上用 typeHandler 属性显式指定这个类。
 */
@MappedJdbcTypes(value = JdbcType.ARRAY, includeNullJdbcType = true)
public class LongListTypeHandler extends BaseTypeHandler<List<Long>> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<Long> parameter, JdbcType jdbcType)
            throws SQLException {
        Long[] arr = parameter == null ? new Long[0] : parameter.toArray(new Long[0]);
        Array array = ps.getConnection().createArrayOf("bigint", arr);
        ps.setArray(i, array);
    }

    @Override
    public List<Long> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toList(rs.getArray(columnName));
    }

    @Override
    public List<Long> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toList(rs.getArray(columnIndex));
    }

    @Override
    public List<Long> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toList(cs.getArray(columnIndex));
    }

    private static List<Long> toList(Array array) throws SQLException {
        if (array == null) return Collections.emptyList();
        Object raw = array.getArray();
        if (raw instanceof Long[] longs) {
            List<Long> out = new ArrayList<>(longs.length);
            for (Long l : longs) out.add(l);
            return out;
        }
        // PG JDBC 驱动有时返 Object[] with Long 元素
        if (raw instanceof Object[] objs) {
            List<Long> out = new ArrayList<>(objs.length);
            for (Object o : objs) {
                if (o instanceof Number n) out.add(n.longValue());
                else if (o != null) out.add(Long.parseLong(o.toString()));
            }
            return out;
        }
        return Collections.emptyList();
    }
}
