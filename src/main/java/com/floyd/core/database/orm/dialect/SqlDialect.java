package com.floyd.core.database.orm.dialect;

import com.floyd.core.database.DatabaseType;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Collects every SQL fragment that differs between the supported databases.
 * <p>
 * Everything else in the ORM layer builds dialect neutral statements and delegates
 * the differences to this interface.
 *
 * @author floyd
 */
public interface SqlDialect {

    /**
     * Returns the database type this dialect belongs to.
     *
     * @return the database type
     */
    DatabaseType type();

    /**
     * Wraps an identifier (table or column name) with the dialect specific quote char.
     *
     * @param identifier the raw identifier
     * @return the quoted identifier
     */
    String quote(String identifier);

    /**
     * Quotes a possibly schema qualified name such as {@code game.player_backpack}, quoting
     * every part separately.
     *
     * @param identifier the raw identifier
     * @return the quoted identifier
     */
    default String quoteQualified(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Identifier must not be blank");
        }
        return Arrays.stream(identifier.split("\\."))
                .map(String::trim)
                .map(this::quote)
                .collect(Collectors.joining("."));
    }

    /**
     * Builds the suffix appended to an {@code INSERT} statement to turn it into an upsert.
     *
     * @param conflictColumns the columns identifying a conflicting row
     * @param updateColumns   the columns updated when a conflict happens
     * @return the SQL suffix, starting with a space
     */
    String upsertSuffix(List<String> conflictColumns, List<String> updateColumns);

    /**
     * Builds an insert statement that only relies on column defaults, used when an entity
     * has no writable column besides a generated primary key.
     *
     * @param quotedTable the already quoted table name
     * @return the SQL statement
     */
    String defaultValuesInsert(String quotedTable);

    /**
     * Converts a boolean into the value bound to a prepared statement.
     *
     * @param value the boolean value
     * @return the JDBC compatible value
     */
    Object bindBoolean(boolean value);

    /**
     * Returns the maximum amount of bind parameters a single statement may carry.
     *
     * @return the parameter limit
     */
    int maxParameters();

    /**
     * Returns whether {@link java.sql.Statement#getGeneratedKeys()} is usable. SQLite returns
     * {@code false} because its driver does not implement the method.
     *
     * @return {@code true} when generated keys can be read through the JDBC API
     */
    default boolean supportsGetGeneratedKeys() {
        return true;
    }

    /**
     * Returns the suffix that makes an {@code INSERT} return the generated key. Only used when
     * {@link #supportsGetGeneratedKeys()} is {@code false}.
     *
     * @param quotedIdColumn the already quoted primary key column
     * @return the SQL suffix, starting with a space
     */
    default String generatedKeyReturning(String quotedIdColumn) {
        throw new UnsupportedOperationException(type() + " does not support RETURNING");
    }

    /**
     * Turns an {@code INSERT} into a statement that skips a row conflicting with an existing one,
     * without updating it.
     * <p>
     * Only uniqueness conflicts (primary key or unique index) are skipped: a {@code NOT NULL},
     * foreign key, check or conversion error still fails, which is what
     * {@code SqlSession#insertIgnore} promises. PostgreSQL and SQLite express that with
     * {@code ON CONFLICT DO NOTHING}; MySQL needs a no-op {@code ON DUPLICATE KEY UPDATE} on the
     * primary key and overrides this method.
     *
     * @param baseInsertSql  the statement built by the ORM
     * @param quotedIdColumn the already quoted primary key column, the conflict target of the
     *                       dialect specific no-op
     * @return the statement that ignores conflicts
     */
    default String insertIgnore(String baseInsertSql, String quotedIdColumn) {
        return baseInsertSql + " ON CONFLICT DO NOTHING";
    }
}
