package com.floyd.core.database.orm.dialect;

import com.floyd.core.database.DatabaseType;

import java.util.EnumMap;
import java.util.Map;

/**
 * Entry point resolving the {@link SqlDialect} matching a {@link DatabaseType}.
 *
 * @author floyd
 */
public final class SqlDialects {

    private static final Map<DatabaseType, SqlDialect> DIALECTS = new EnumMap<>(DatabaseType.class);

    static {
        DIALECTS.put(DatabaseType.MYSQL, new MySqlDialect());
        DIALECTS.put(DatabaseType.PGSQL, new PostgreSqlDialect());
        DIALECTS.put(DatabaseType.SQLITE, new SqliteDialect());
    }

    private SqlDialects() {
    }

    /**
     * Returns the dialect for the given database type.
     *
     * @param type the database type
     * @return the matching dialect
     * @throws IllegalArgumentException if the type is not supported
     */
    public static SqlDialect of(DatabaseType type) {
        SqlDialect dialect = type == null ? null : DIALECTS.get(type);
        if (dialect == null) {
            throw new IllegalArgumentException("Unsupported database type: " + type);
        }
        return dialect;
    }
}
