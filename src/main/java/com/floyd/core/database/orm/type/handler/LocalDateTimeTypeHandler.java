package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;

/**
 * Maps a column to {@link LocalDateTime}, stored as a JDBC timestamp.
 *
 * @author floyd
 */
public class LocalDateTimeTypeHandler implements TypeHandler<LocalDateTime> {

    @Override
    public LocalDateTime read(ResultSet resultSet, int index) throws SQLException {
        return TemporalSupport.toLocalDateTime(resultSet.getObject(index));
    }

    @Override
    public void write(PreparedStatement statement, int index, LocalDateTime value, SqlDialect dialect)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.TIMESTAMP);
            return;
        }
        statement.setTimestamp(index, Timestamp.valueOf(value));
    }

    @Override
    public int sqlType() {
        return Types.TIMESTAMP;
    }

    @Override
    public Object toParameter(LocalDateTime value, SqlDialect dialect) {
        return value == null ? null : Timestamp.valueOf(value);
    }
}
