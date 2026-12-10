package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@link Double}, preserving SQL {@code NULL}.
 *
 * @author floyd
 */
public class DoubleTypeHandler implements TypeHandler<Double> {

    @Override
    public Double read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.doubleValue();
        }
        return Double.valueOf(raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, Double value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.DOUBLE);
            return;
        }
        statement.setDouble(index, value);
    }

    @Override
    public int sqlType() {
        return Types.DOUBLE;
    }
}
