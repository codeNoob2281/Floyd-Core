package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.Date;

/**
 * Maps a column to {@link Date}, stored as a JDBC timestamp.
 * <p>
 * New entities should prefer {@link Instant}, {@link java.time.LocalDateTime} or
 * {@link java.time.LocalDate}; this handler keeps legacy {@code java.util.Date} fields usable.
 *
 * @author huangzf
 */
public class DateTypeHandler implements TypeHandler<Date> {

    @Override
    public Date read(ResultSet resultSet, int index) throws SQLException {
        Instant instant = TemporalSupport.toInstant(resultSet.getObject(index));
        return instant == null ? null : Date.from(instant);
    }

    @Override
    public void write(PreparedStatement statement, int index, Date value, SqlDialect dialect)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.TIMESTAMP);
            return;
        }
        statement.setTimestamp(index, new Timestamp(value.getTime()));
    }

    @Override
    public int sqlType() {
        return Types.TIMESTAMP;
    }

    @Override
    public Object toParameter(Date value, SqlDialect dialect) {
        return value == null ? null : new Timestamp(value.getTime());
    }
}
