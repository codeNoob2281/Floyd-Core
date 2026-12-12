package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;

/**
 * Maps a column to {@link Instant}, stored as a JDBC timestamp.
 *
 * @author floyd
 */
public class InstantTypeHandler implements TypeHandler<Instant> {

    @Override
    public Instant read(ResultSet resultSet, int index) throws SQLException {
        return TemporalSupport.toInstant(resultSet.getObject(index));
    }

    @Override
    public void write(PreparedStatement statement, int index, Instant value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.TIMESTAMP);
            return;
        }
        statement.setTimestamp(index, Timestamp.from(value));
    }

    @Override
    public int sqlType() {
        return Types.TIMESTAMP;
    }

    @Override
    public Object toParameter(Instant value, SqlDialect dialect) {
        return value == null ? null : Timestamp.from(value);
    }
}
