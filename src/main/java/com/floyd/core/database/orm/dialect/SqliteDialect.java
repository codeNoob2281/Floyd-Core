package com.floyd.core.database.orm.dialect;

import com.floyd.core.database.DatabaseType;

import java.util.List;
import java.util.stream.Collectors;

/**
 * SQLite dialect.
 *
 * @author floyd
 */
public class SqliteDialect extends AbstractSqlDialect {

    /**
     * SQLite limits the amount of host parameters per statement, so batch chunks stay small.
     */
    private static final int MAX_PARAMETERS = 999;

    public SqliteDialect() {
        super(DatabaseType.SQLITE, "\"");
    }

    @Override
    public String upsertSuffix(List<String> conflictColumns, List<String> updateColumns) {
        if (conflictColumns == null || conflictColumns.isEmpty()) {
            throw new IllegalArgumentException("Upsert requires at least one conflict column");
        }
        if (updateColumns == null || updateColumns.isEmpty()) {
            throw new IllegalArgumentException("Upsert requires at least one update column");
        }
        return " ON CONFLICT (" + conflictColumns.stream()
                .map(this::quote)
                .collect(Collectors.joining(", ")) + ") DO UPDATE SET " + updateColumns.stream()
                .map(column -> quote(column) + " = EXCLUDED." + quote(column))
                .collect(Collectors.joining(", "));
    }

    @Override
    public String defaultValuesInsert(String quotedTable) {
        return "INSERT INTO " + quotedTable + " DEFAULT VALUES";
    }

    @Override
    public Object bindBoolean(boolean value) {
        return value ? 1 : 0;
    }

    @Override
    public int maxParameters() {
        return MAX_PARAMETERS;
    }

    @Override
    public boolean supportsGetGeneratedKeys() {
        return false;
    }

    @Override
    public String generatedKeyReturning(String quotedIdColumn) {
        return " RETURNING " + quotedIdColumn;
    }
}
