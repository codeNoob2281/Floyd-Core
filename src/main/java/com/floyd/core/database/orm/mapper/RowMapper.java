package com.floyd.core.database.orm.mapper;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Turns the current row of a result set into an object.
 *
 * @param <T> the produced type
 * @author floyd
 */
@FunctionalInterface
public interface RowMapper<T> {

    /**
     * Maps the current row.
     *
     * @param resultSet the result set positioned on a row
     * @return the mapped object
     * @throws SQLException if the driver fails
     */
    T map(ResultSet resultSet) throws SQLException;
}
