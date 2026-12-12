package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.UUID;

/**
 * Maps a column to {@link UUID}, stored as the canonical 36 character string.
 * Reads also accept a 16 byte binary column.
 *
 * @author floyd
 */
public class UuidTypeHandler implements TypeHandler<UUID> {

    @Override
    public UUID read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (raw instanceof UUID value) {
            return value;
        }
        if (raw instanceof byte[] bytes) {
            if (bytes.length != 16) {
                throw new SQLException("Cannot read UUID from a " + bytes.length + " byte column");
            }
            java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(bytes);
            return new UUID(buffer.getLong(), buffer.getLong());
        }
        return UUID.fromString(raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, UUID value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
            return;
        }
        statement.setString(index, value.toString());
    }

    @Override
    public int sqlType() {
        return Types.VARCHAR;
    }

    @Override
    public Object toParameter(UUID value, SqlDialect dialect) {
        return value == null ? null : value.toString();
    }
}
