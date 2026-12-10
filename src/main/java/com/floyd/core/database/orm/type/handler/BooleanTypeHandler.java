package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@link Boolean}. Accepts the three shapes drivers return for booleans:
 * {@link Boolean} (PostgreSQL), {@link Number} (MySQL {@code TINYINT(1)}, SQLite) and text.
 *
 * @author floyd
 */
public class BooleanTypeHandler implements TypeHandler<Boolean> {

    @Override
    public Boolean read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        if (raw instanceof Number number) {
            return number.intValue() != 0;
        }
        return Boolean.valueOf(raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, Boolean value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BOOLEAN);
            return;
        }
        statement.setObject(index, dialect.bindBoolean(value));
    }

    @Override
    public int sqlType() {
        return Types.BOOLEAN;
    }

    @Override
    public Object toParameter(Boolean value, SqlDialect dialect) {
        return value == null ? null : dialect.bindBoolean(value);
    }
}
