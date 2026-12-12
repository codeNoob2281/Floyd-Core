package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;

/**
 * Maps a column to {@link LocalDate}, stored as a JDBC date.
 *
 * @author floyd
 */
public class LocalDateTypeHandler implements TypeHandler<LocalDate> {

    @Override
    public LocalDate read(ResultSet resultSet, int index) throws SQLException {
        return TemporalSupport.toLocalDate(resultSet.getObject(index));
    }

    @Override
    public void write(PreparedStatement statement, int index, LocalDate value, SqlDialect dialect)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.DATE);
            return;
        }
        statement.setDate(index, java.sql.Date.valueOf(value));
    }

    @Override
    public int sqlType() {
        return Types.DATE;
    }

    @Override
    public Object toParameter(LocalDate value, SqlDialect dialect) {
        return value == null ? null : java.sql.Date.valueOf(value);
    }
}
