package com.floyd.core.database.orm.dialect;

import com.floyd.core.database.DatabaseType;

/**
 * Base dialect holding the identifier quoting rule shared by every implementation.
 *
 * @author floyd
 */
abstract class AbstractSqlDialect implements SqlDialect {

    private final DatabaseType type;
    private final String quoteChar;

    protected AbstractSqlDialect(DatabaseType type, String quoteChar) {
        this.type = type;
        this.quoteChar = quoteChar;
    }

    @Override
    public DatabaseType type() {
        return type;
    }

    @Override
    public String quote(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Identifier must not be blank");
        }
        return quoteChar + identifier.replace(quoteChar, quoteChar + quoteChar) + quoteChar;
    }
}
