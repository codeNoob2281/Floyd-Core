package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to {@code byte[]}, preserving SQL {@code NULL}.
 *
 * @author floyd
 */
public class ByteArrayTypeHandler implements TypeHandler<byte[]> {

    @Override
    public byte[] read(ResultSet resultSet, int index) throws SQLException {
        return resultSet.getBytes(index);
    }

    @Override
    public void write(PreparedStatement statement, int index, byte[] value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARBINARY);
            return;
        }
        statement.setBytes(index, value);
    }

    @Override
    public int sqlType() {
        return Types.VARBINARY;
    }
}
