package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.annotation.EnumType;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Maps a column to an enum constant, stored by name or by ordinal.
 *
 * @param <E> the enum type
 * @author floyd
 */
public class EnumTypeHandler<E extends Enum<E>> implements TypeHandler<E> {

    private final Class<E> enumType;
    private final EnumType storage;

    public EnumTypeHandler(Class<E> enumType, EnumType storage) {
        this.enumType = enumType;
        this.storage = storage == null ? EnumType.NAME : storage;
    }

    @Override
    public E read(ResultSet resultSet, int index) throws SQLException {
        Object raw = resultSet.getObject(index);
        if (raw == null) {
            return null;
        }
        if (storage == EnumType.ORDINAL) {
            int ordinal = raw instanceof Number number ? number.intValue() : Integer.parseInt(raw.toString());
            E[] constants = enumType.getEnumConstants();
            if (ordinal < 0 || ordinal >= constants.length) {
                throw new SQLException("Ordinal " + ordinal + " is out of range for enum " + enumType.getName());
            }
            return constants[ordinal];
        }
        return Enum.valueOf(enumType, raw.toString());
    }

    @Override
    public void write(PreparedStatement statement, int index, E value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, storage == EnumType.ORDINAL ? Types.INTEGER : Types.VARCHAR);
            return;
        }
        if (storage == EnumType.ORDINAL) {
            statement.setInt(index, value.ordinal());
            return;
        }
        statement.setString(index, value.name());
    }

    @Override
    public int sqlType() {
        return storage == EnumType.ORDINAL ? Types.INTEGER : Types.VARCHAR;
    }

    @Override
    public Object toParameter(E value, SqlDialect dialect) {
        if (value == null) {
            return null;
        }
        return storage == EnumType.ORDINAL ? value.ordinal() : value.name();
    }
}
