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

    @Override
    public String insertIgnore(String baseInsertSql) {
        if (!baseInsertSql.startsWith("INSERT INTO")) {
            throw new IllegalArgumentException("MySQL insert ignore expects an INSERT INTO statement, got: "
                    + baseInsertSql);
        }
        return "INSERT IGNORE INTO" + baseInsertSql.substring("INSERT INTO".length());
    }
}
