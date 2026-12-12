package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@link String}.
 *
 * @author floyd
 */
public class StringTypeHandler implements TypeHandler<String> {

    @Override
    public String read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        return raw == null ? null : raw.toString();
    }

    @Override
    public void write(PreparedStatement statement, int index, String value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
            return;
        }
        statement.setString(index, value);
    }

    @Override
    public int sqlType() {
        return Types.VARCHAR;
    }
}
