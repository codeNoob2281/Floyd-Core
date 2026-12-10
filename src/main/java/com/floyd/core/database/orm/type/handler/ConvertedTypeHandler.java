package com.floyd.core.database.orm.type.handler;

import com.floyd.core.database.orm.converter.ValueConverter;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Adapts a {@link ValueConverter} to the {@link TypeHandler} contract: the attribute value is
 * converted into the column type before the delegate handler binds it.
 *
 * @param <A> the attribute type
 * @param <B> the column type
 * @author floyd
 */
public class ConvertedTypeHandler<A, B> implements TypeHandler<A> {

    private final ValueConverter<A, B> converter;
    private final TypeHandler<B> delegate;

    public ConvertedTypeHandler(ValueConverter<A, B> converter, TypeHandler<B> delegate) {
        this.converter = converter;
        this.delegate = delegate;
    }

    @Override
    public A read(ResultSet resultSet, int index) throws SQLException {
        B raw = delegate.read(resultSet, index);
        return raw == null ? null : converter.fromDatabase(raw);
    }

    @Override
    public void write(PreparedStatement statement, int index, A value, SqlDialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(index, delegate.sqlType());
            return;
        }
        delegate.write(statement, index, converter.toDatabase(value), dialect);
    }

    @Override
    public int sqlType() {
        return delegate.sqlType();
    }

    @Override
    public Object toParameter(A value, SqlDialect dialect) {
        if (value == null) {
            return null;
        }
        return delegate.toParameter(converter.toDatabase(value), dialect);
    }
}
