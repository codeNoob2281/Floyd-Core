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

    /**
     * Converts a value into the object bound to a statement when the ORM binds a parameter
     * outside the entity mapping, for example a condition value.
     * <p>
     * Entity writes go through {@link #write} and do not need this method. Condition values are
     * bound with {@link java.sql.PreparedStatement#setObject(int, Object)}, so types such as
     * {@link java.util.UUID} or {@link java.time.Instant} must be converted here, otherwise a
     * driver may store a different representation and the comparison silently matches nothing.
     *
     * @param value   the value to convert, may be {@code null}
     * @param dialect the active dialect, used for values such as booleans
     * @return the value bound to the statement
     */
    default Object toParameter(T value, SqlDialect dialect) {
        return value;
    }
}
