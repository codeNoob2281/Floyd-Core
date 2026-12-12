package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@link BigDecimal}, preserving SQL {@code NULL}.
 *
 * @author floyd
 */
public class BigDecimalTypeHandler implements TypeHandler<BigDecimal> {

    @Override
    public BigDecimal read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (raw instanceof BigDecimal value) {
            return value;
        }
        return new BigDecimal(raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, BigDecimal value, SqlDialect dialect)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.DECIMAL);
            return;
        }
        statement.setBigDecimal(index, value);
    }

    @Override
    public int sqlType() {
        return Types.DECIMAL;
    }
}
