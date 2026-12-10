package com.floyd.core.database.orm.dialect;

import java.util.Arrays;

/**
 * Immutable pair of a SQL statement and its bound parameters.
 *
 * @author floyd
 */
public final class SqlAndParams {

    private final String sql;
    private final Object[] params;

    public SqlAndParams(String sql, Object... params) {
        this.sql = sql;
        this.params = params == null ? new Object[0] : params.clone();
    }

    public String sql() {
        return sql;
    }

    public Object[] params() {
        return params.clone();
    }

    @Override
    public String toString() {
        return "SqlAndParams{sql='" + sql + "', params=" + Arrays.toString(params) + "}";
    }
}
