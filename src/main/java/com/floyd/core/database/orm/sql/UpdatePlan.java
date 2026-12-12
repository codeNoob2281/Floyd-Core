package com.floyd.core.database.orm.sql;

import com.floyd.core.database.orm.meta.ColumnMeta;

import java.util.List;

/**
 * An {@code UPDATE} statement together with the columns whose values must be bound, in order.
 * The primary key placeholder is bound after those columns.
 *
 * @param sql     the statement
 * @param columns the columns bound to the {@code SET} placeholders
 * @author floyd
 */
public record UpdatePlan(String sql, List<ColumnMeta> columns) {
}
