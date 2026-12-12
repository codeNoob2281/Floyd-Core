package com.floyd.core.database.orm.sql;

import com.floyd.core.database.orm.dialect.SqlAndParams;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.database.orm.meta.ColumnMeta;
import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Builds the statements the ORM runs. Every method is pure: it only reads entity metadata and
 * the dialect, so the generated SQL can be asserted without a database.
 *
 * @author floyd
 */
public final class SqlGenerator {

    private SqlGenerator() {
    }

    /**
     * Builds a {@code SELECT} returning every mapped column.
     *
     * @param meta      the entity metadata
     * @param condition the filter, may be {@code null}
     * @param sort      the ordering, may be {@code null}
     * @param dialect   the active dialect
     * @return the statement and its parameters
     */
    public static SqlAndParams select(EntityMeta<?> meta, Condition<?> condition, Sort<?> sort, SqlDialect dialect) {
        String sql = "SELECT " + meta.columns().stream()
                .map(column -> dialect.quote(column.columnName()))
                .collect(Collectors.joining(", "))
                + " FROM " + dialect.quoteQualified(meta.tableName());
        List<Object> params = new ArrayList<>();
        sql = appendWhere(sql, meta, condition, dialect, params);
        if (sort != null && !sort.isEmpty()) {
            sql = sql + " ORDER BY " + sort.render(meta, dialect);
        }
        return new SqlAndParams(sql, params.toArray());
    }

    /**
     * Builds a {@code SELECT} by primary key. The key placeholder is bound by the caller.
     *
     * @param meta    the entity metadata
     * @param dialect the active dialect
     * @return the statement without parameters
     */
    public static SqlAndParams selectById(EntityMeta<?> meta, SqlDialect dialect) {
        String sql = "SELECT " + meta.columns().stream()
                .map(column -> dialect.quote(column.columnName()))
                .collect(Collectors.joining(", "))
                + " FROM " + dialect.quoteQualified(meta.tableName())
                + " WHERE " + dialect.quote(meta.idColumn().columnName()) + " = ?";
        return new SqlAndParams(sql);
    }

    /**
     * Builds a {@code SELECT} that stops after two rows, the shortest statement able to tell an
     * empty result, a single row and a duplicate apart. Loading the whole result set just to
     * detect a duplicate would pull a large table into memory before failing.
     *
     * @param meta      the entity metadata
     * @param condition the filter, may be {@code null}
     * @param dialect   the active dialect
     * @return the statement and its parameters
     */
    public static SqlAndParams selectOne(EntityMeta<?> meta, Condition<?> condition, SqlDialect dialect) {
        String sql = "SELECT " + meta.columns().stream()
                .map(column -> dialect.quote(column.columnName()))
                .collect(Collectors.joining(", "))
                + " FROM " + dialect.quoteQualified(meta.tableName());
        List<Object> params = new ArrayList<>();
        sql = appendWhere(sql, meta, condition, dialect, params);
        return new SqlAndParams(sql + " LIMIT 2", params.toArray());
    }

    /**
     * Builds a {@code SELECT COUNT(1)}.
     *
     * @param meta      the entity metadata
     * @param condition the filter, may be {@code null}
     * @param dialect   the active dialect
     * @return the statement and its parameters
     */
    public static SqlAndParams count(EntityMeta<?> meta, Condition<?> condition, SqlDialect dialect) {
        String sql = "SELECT COUNT(1) FROM " + dialect.quoteQualified(meta.tableName());
        List<Object> params = new ArrayList<>();
        sql = appendWhere(sql, meta, condition, dialect, params);
        return new SqlAndParams(sql, params.toArray());
    }

    /**
     * Builds an {@code INSERT}. Entities whose only column is a generated key fall back to the
     * dialect specific "default values" form.
     *
     * @param meta    the entity metadata
     * @param dialect the active dialect
     * @return the statement and the columns to bind
     */
    public static InsertPlan insert(EntityMeta<?> meta, SqlDialect dialect) {
        String table = dialect.quoteQualified(meta.tableName());
        List<ColumnMeta> columns = meta.insertColumns();
        if (columns.isEmpty()) {
            return new InsertPlan(dialect.defaultValuesInsert(table), List.of());
        }
        String columnList = columns.stream()
                .map(column -> dialect.quote(column.columnName()))
                .collect(Collectors.joining(", "));
        String placeholders = columns.stream()
                .map(column -> "?")
                .collect(Collectors.joining(", "));
        return new InsertPlan("INSERT INTO " + table + " (" + columnList + ") VALUES (" + placeholders + ")",
                columns);
    }

    /**
     * Builds an insert that skips a row conflicting on a unique key instead of failing or
     * overwriting it. Every other constraint violation still fails.
     *
     * @param meta    the entity metadata
     * @param dialect the active dialect
     * @return the statement and the columns to bind
     */
    public static InsertPlan insertIgnore(EntityMeta<?> meta, SqlDialect dialect) {
        InsertPlan insert = insert(meta, dialect);
        if (insert.columns().isEmpty()) {
            throw new OrmException("Entity " + meta.type().getName()
                    + " has no insertable column besides the generated key, insertIgnore needs at least one");
        }
        String quotedId = dialect.quote(meta.idColumn().columnName());
        return new InsertPlan(dialect.insertIgnore(insert.sql(), quotedId), insert.columns());
    }

    /**
     * Builds an {@code INSERT ... ON CONFLICT} keyed on the primary key.
     *
     * @param meta    the entity metadata
     * @param dialect the active dialect
     * @return the statement and the columns to bind
     */
    public static InsertPlan upsert(EntityMeta<?> meta, SqlDialect dialect) {
        if (meta.idColumn().isDatabaseGenerated()) {
            throw new OrmException("Entity " + meta.type().getName()
                    + " uses an auto generated primary key, upsert needs an assigned key"
                    + " (IdStrategy.INPUT, UUID or SNOWFLAKE)");
        }
        if (meta.isVersioned()) {
            throw new OrmException("Entity " + meta.type().getName()
                    + " uses @Version, upsert overwrites the conflicting row by primary key and"
                    + " would bypass the optimistic lock; use updateById instead");
        }
        InsertPlan insert = insert(meta, dialect);
        if (insert.columns().isEmpty()) {
            throw new OrmException("Entity " + meta.type().getName() + " has no column to upsert");
        }
        List<String> updateColumns = meta.updatableColumns().stream()
                .map(ColumnMeta::columnName)
                .toList();
        if (updateColumns.isEmpty()) {
            throw new OrmException("Entity " + meta.type().getName() + " has no updatable column to upsert");
        }
        String suffix = dialect.upsertSuffix(List.of(meta.idColumn().columnName()), updateColumns);
        return new InsertPlan(insert.sql() + suffix, insert.columns());
    }

    /**
     * Builds an {@code UPDATE} by primary key writing every updatable column.
     *
     * @param meta    the entity metadata
     * @param dialect the active dialect
     * @return the statement and the columns to bind before the key
     */
    public static UpdatePlan updateById(EntityMeta<?> meta, SqlDialect dialect) {
        return update(meta, meta.updatableColumns(), dialect);
    }

    /**
     * Builds an {@code UPDATE} by primary key writing only the given columns, used by selective
     * updates where {@code null} fields must be left untouched.
     *
     * @param meta    the entity metadata
     * @param columns the columns to write, must not be empty
     * @param dialect the active dialect
     * @return the statement and the columns to bind before the key
     */
    public static UpdatePlan update(EntityMeta<?> meta, List<ColumnMeta> columns, SqlDialect dialect) {
        if (columns == null || columns.isEmpty()) {
            throw new IllegalArgumentException("An update needs at least one column");
        }
        StringBuilder assignments = new StringBuilder(columns.stream()
                .map(column -> dialect.quote(column.columnName()) + " = ?")
                .collect(Collectors.joining(", ")));
        StringBuilder sql = new StringBuilder("UPDATE ").append(dialect.quoteQualified(meta.tableName()))
                .append(" SET ");
        ColumnMeta versionColumn = meta.versionColumn();
        if (versionColumn != null) {
            // Optimistic lock: bump the version as an expression, it is never a bound parameter
            assignments.append(", ").append(dialect.quote(versionColumn.columnName()))
                    .append(" = ").append(dialect.quote(versionColumn.columnName())).append(" + 1");
        }
        sql.append(assignments)
                .append(" WHERE ").append(dialect.quote(meta.idColumn().columnName())).append(" = ?");
        if (versionColumn != null) {
            sql.append(" AND ").append(dialect.quote(versionColumn.columnName())).append(" = ?");
        }
        return new UpdatePlan(sql.toString(), columns, versionColumn);
    }

    /**
     * Builds a {@code DELETE} by primary key.
     *
     * @param meta    the entity metadata
     * @param id      the primary key value
     * @param dialect the active dialect
     * @return the statement and the key parameter
     */
    public static SqlAndParams deleteById(EntityMeta<?> meta, Object id, SqlDialect dialect) {
        String sql = "DELETE FROM " + dialect.quoteQualified(meta.tableName())
                + " WHERE " + dialect.quote(meta.idColumn().columnName()) + " = ?";
        return new SqlAndParams(sql, id);
    }

    /**
     * Builds a {@code DELETE} for a condition. An empty condition is rejected so a bug cannot
     * wipe the whole table, and {@link Condition} rejects the empty {@code NOT IN} that used to
     * render an always true filter.
     *
     * @param meta      the entity metadata
     * @param condition the filter
     * @param dialect   the active dialect
     * @return the statement and its parameters
     */
    public static SqlAndParams delete(EntityMeta<?> meta, Condition<?> condition, SqlDialect dialect) {
        if (condition == null || condition.isEmpty()) {
            throw new IllegalArgumentException("Refusing to delete every row of " + meta.tableName()
                    + ", pass a condition");
        }
        SqlAndParams where = condition.toSql(meta, dialect);
        String sql = "DELETE FROM " + dialect.quoteQualified(meta.tableName()) + " WHERE " + where.sql();
        return new SqlAndParams(sql, where.params());
    }

    private static String appendWhere(String sql, EntityMeta<?> meta, Condition<?> condition, SqlDialect dialect,
                                      List<Object> params) {
        if (condition == null || condition.isEmpty()) {
            return sql;
        }
        SqlAndParams where = condition.toSql(meta, dialect);
        params.addAll(Arrays.asList(where.params()));
        return sql + " WHERE " + where.sql();
    }
}

