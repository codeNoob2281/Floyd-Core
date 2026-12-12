package com.floyd.core.database.orm.sql;

import com.floyd.core.database.orm.meta.ColumnMeta;

import java.util.List;

/**
 * An {@code INSERT} statement together with the columns whose values must be bound, in order.
 *
 * @param sql     the statement
 * @param columns the columns bound to the placeholders
 * @author floyd
 */
public record InsertPlan(String sql, List<ColumnMeta> columns) {
}
