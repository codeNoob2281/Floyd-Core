package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@link Long}, preserving SQL {@code NULL}.
 *
 * @author floyd
 */
public class LongTypeHandler implements TypeHandler<Long> {

    @Override
    public Long read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, Long value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
            return;
        }
        statement.setLong(index, value);
    }

    @Override
    public int sqlType() {
        return Types.BIGINT;
    }
}
