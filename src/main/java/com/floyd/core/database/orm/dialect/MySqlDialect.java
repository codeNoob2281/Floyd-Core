package com.floyd.core.database.orm.dialect;

import com.floyd.core.database.DatabaseType;

import java.util.List;
import java.util.stream.Collectors;

/**
 * MySQL dialect.
 *
 * @author floyd
 */
public class MySqlDialect extends AbstractSqlDialect {

    private static final int MAX_PARAMETERS = 65535;

    public MySqlDialect() {
        super(DatabaseType.MYSQL, "`");
    }

    @Override
    public String upsertSuffix(List<String> conflictColumns, List<String> updateColumns) {
        if (updateColumns == null || updateColumns.isEmpty()) {
            throw new IllegalArgumentException("Upsert requires at least one update column");
        }
        // VALUES(col) is deprecated since MySQL 8.0.20 in favour of a row alias
        // (INSERT ... AS new ON DUPLICATE KEY UPDATE col = new.col), but the alias needs 8.0.19+
        // and MariaDB does not support it at all, so the deprecated form stays until the
        // supported database range moves up.
        return " ON DUPLICATE KEY UPDATE " + updateColumns.stream()
                .map(column -> quote(column) + " = VALUES(" + quote(column) + ")")
                .collect(Collectors.joining(", "));
    }

    @Override
    public String defaultValuesInsert(String quotedTable) {
        return "INSERT INTO " + quotedTable + " () VALUES ()";
    }

    @Override
    public Object bindBoolean(boolean value) {
        return value ? 1 : 0;
    }

    @Override
    public int maxParameters() {
        return MAX_PARAMETERS;
    }

    /**
     * Rewrites the statement as {@code INSERT IGNORE}, which skips a conflicting row. Unlike the
     * {@code ON CONFLICT DO NOTHING} used by the other dialects it also downgrades data
     * truncation, {@code NOT NULL} violations and conversion errors to warnings, so a malformed
     * row is dropped as quietly as a duplicate.
     */
    @Override
    public String insertIgnore(String baseInsertSql) {
        if (!baseInsertSql.startsWith("INSERT INTO")) {
            throw new IllegalArgumentException("MySQL insert ignore expects an INSERT INTO statement, got: "
                    + baseInsertSql);
        }
        return "INSERT IGNORE INTO" + baseInsertSql.substring("INSERT INTO".length());
    }
}
