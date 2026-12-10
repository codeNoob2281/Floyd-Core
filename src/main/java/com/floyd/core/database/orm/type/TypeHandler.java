package com.floyd.core.database.orm.type;

import com.floyd.core.database.orm.dialect.SqlDialect;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Reads a column value into a Java type and binds a Java value into a statement.
 * <p>
 * Implementations must preserve SQL {@code NULL}: {@link #read} returns {@code null}
 * instead of a primitive default, and {@link #write} binds {@link java.sql.Types#NULL}.
 *
 * @param <T> the Java type handled
 * @author floyd
 */
public interface TypeHandler<T> {

    /**
     * Reads the value at {@code index} (1 based).
     *
     * @param resultSet the result set positioned on a row
     * @param index     the column index
     * @return the value, or {@code null} when the column is SQL {@code NULL}
     * @throws SQLException if the driver fails
     */
    T read(ResultSet resultSet, int index) throws SQLException;

    /**
     * Binds the value at {@code index} (1 based).
     *
     * @param statement the prepared statement
     * @param index     the parameter index
     * @param value     the value, may be {@code null}
     * @param dialect   the active dialect, used for values such as booleans
     * @throws SQLException if the driver fails
     */
    void write(PreparedStatement statement, int index, T value, SqlDialect dialect) throws SQLException;

    /**
     * Returns the {@link java.sql.Types} constant used when binding {@code NULL}.
     *
     * @return the JDBC type
     */
    int sqlType();
}
