package com.floyd.core.database.orm.sql;

import com.floyd.core.database.orm.meta.ColumnMeta;

import java.util.List;

/**
 * An {@code UPDATE} statement together with the columns whose values must be bound, in order.
 * The primary key placeholder is bound after those columns; when the entity is versioned, the
 * optimistic lock placeholder ({@code AND version = ?}) is bound last, using the expected version
 * read from the entity before the update.
 *
 * @param sql           the statement
 * @param columns       the columns bound to the {@code SET} placeholders
 * @param versionColumn the optimistic lock column, or {@code null} when the entity is not versioned
 * @author floyd
 */
public record UpdatePlan(String sql, List<ColumnMeta> columns, ColumnMeta versionColumn) {

    /**
     * Creates a plan without optimistic locking.
     *
     * @param sql     the statement
     * @param columns the columns bound to the {@code SET} placeholders
     */
    public UpdatePlan(String sql, List<ColumnMeta> columns) {
        this(sql, columns, null);
    }

    /**
     * Returns whether the statement carries an optimistic lock placeholder.
     *
     * @return {@code true} when a version column must be bound
     */
    public boolean isVersioned() {
        return versionColumn != null;
    }
}
