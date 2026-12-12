package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@link Integer}. Reads through {@link ResultSet#getObject(int)} so SQL
 * {@code NULL} stays {@code null} instead of collapsing to {@code 0}.
 *
 * @author floyd
 */
public class IntegerTypeHandler implements TypeHandler<Integer> {

    @Override
    public Integer read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.intValue();
        }
        return Integer.valueOf(raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, Integer value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.INTEGER);
            return;
        }
        statement.setInt(index, value);
    }

    @Override
    public int sqlType() {
        return Types.INTEGER;
    }
}
