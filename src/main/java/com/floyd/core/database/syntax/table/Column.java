package com.floyd.core.database.syntax.table;

import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.fields.Field;
import com.floyd.core.database.syntax.Syntax;

public abstract class Column implements Syntax {

    protected Field<?> column;
    protected DatabaseType databaseType;
    protected boolean primary = false;
    protected boolean serial = false;
    protected boolean notNull = false;
    protected boolean unique = false;
    protected Field<?>[] joinUnique = null;
    protected String foreignTableName = null;
    protected Field<?> foreignColumn = null;
    protected String defaultValue = null;

    public static Column of(Field<?> column) {
        return of(column, DatabaseManager.instance.getType());
    }

    /**
     * Builds a column definition for an explicit database type, without touching the
     * {@code DatabaseManager} singleton.
     * <p>
     * The switch is exhaustive on purpose: a new {@code DatabaseType} constant breaks the build
     * here instead of silently falling through to a runtime exception.
     *
     * @param column the column field
     * @param type   target database type
     * @return a column definition rendered for the given dialect
     */
    public static Column of(Field<?> column, DatabaseType type) {
        return switch (type) {
            case PGSQL -> new pgsql_impl(column, type);
            case SQLITE -> new sqlite_impl(column, type);
            case MYSQL -> new mysql_impl(column, type);
        };
    }

    private Column(Field<?> field, DatabaseType databaseType) {
        this.column = field;
        this.databaseType = databaseType;
    }

    public Field<?> getColumn() {
        return column;
    }

    public Column primary() {
        this.primary = true;
        return this;
    }

    public Column serial() {
        this.serial = true;
        return this;
    }

    public Column foreign(String tableName, Field<?> column) {
        this.foreignTableName = tableName;
        this.foreignColumn = column;
        return this;
    }

    public Column notNull() {
        this.notNull = true;
        return this;
    }

    public Column unique() {
        this.unique = true;
        return this;
    }

    public Column unique(Field<?>... fields) {
        this.joinUnique = fields;
        return this;
    }

    public Column defaultSqlVal(String value) {
        this.defaultValue = value;
        return this;
    }

    // Implementation of jdbc methods

    private static class sqlite_impl extends Column {
        public sqlite_impl(Field<?> field, DatabaseType databaseType) {
            super(field, databaseType);
        }

        @Override
        public String getSql() {
            StringBuilder sql = new StringBuilder();
            sql.append(column.getName()).append(" ").append(column.getSqlTypeStr(databaseType));
            if (primary) {
                sql.append(" PRIMARY KEY");
            }
            if (serial) {
                sql.append(" AUTOINCREMENT");
            }
            if (notNull) {
                sql.append(" NOT NULL");
            }
            if (unique) {
                sql.append(" UNIQUE");
            }
            if (defaultValue != null) {
                sql.append(" DEFAULT ").append(defaultValue);
            }
            if (joinUnique != null) {
                sql.append(" UNIQUE (");
                for (Field<?> field : joinUnique) {
                    sql.append(field.getName()).append(", ");
                }
                sql.delete(sql.length() - 2, sql.length());
                sql.append(")");
            }
            if (foreignTableName != null && foreignColumn != null) {
                sql.append(" REFERENCES ").append(foreignTableName).append("(").append(foreignColumn.getName()).append(") ON DELETE CASCADE");
            }
            return sql.toString();
        }
    }

    private static class mysql_impl extends Column {
        public mysql_impl(Field<?> field, DatabaseType databaseType) {
            super(field, databaseType);
        }

        @Override
        public String getSql() {
            StringBuilder sql = new StringBuilder();
            sql.append(column.getName()).append(" ").append(column.getSqlTypeStr(databaseType));
            if (primary) {
                sql.append(" PRIMARY KEY");
            }
            if (serial) {
                sql.append(" AUTO_INCREMENT");
            }
            if (notNull) {
                sql.append(" NOT NULL");
            }
            if (unique) {
                sql.append(" UNIQUE");
            }
            if (defaultValue != null) {
                sql.append(" DEFAULT ").append(defaultValue);
            }
            if (joinUnique != null) {
                sql.append(" UNIQUE (");
                for (Field<?> field : joinUnique) {
                    sql.append(field.getName()).append(", ");
                }
                sql.delete(sql.length() - 2, sql.length());
                sql.append(")");
            }
            if (foreignTableName != null && foreignColumn != null) {
                sql.append(" REFERENCES ").append(foreignTableName).append("(").append(foreignColumn.getName()).append(") ON DELETE CASCADE");
            }
            return sql.toString();
        }
    }

    private static class pgsql_impl extends Column {
        public pgsql_impl(Field<?> column, DatabaseType databaseType) {
            super(column, databaseType);
        }

        @Override
        public String getSql() {
            StringBuilder sql = new StringBuilder();
            sql.append(column.getName()).append(" ");
            if (serial) {
                sql.append("SERIAL");
            } else {
                sql.append(column.getSqlTypeStr(databaseType));
                if (notNull) {
                    sql.append(" NOT NULL");
                }
                if (unique) {
                    sql.append(" UNIQUE");
                }
                if (defaultValue != null) {
                    sql.append(" DEFAULT ").append(defaultValue);
                }
            }
            if (primary) {
                sql.append(" PRIMARY KEY");
            }
            if (joinUnique != null) {
                sql.append(" UNIQUE (");
                for (Field<?> field : joinUnique) {
                    sql.append(field.getName()).append(", ");
                }
                sql.delete(sql.length() - 2, sql.length());
                sql.append(")");
            }
            if (foreignTableName != null && foreignColumn != null) {
                sql.append(" REFERENCES ").append(foreignTableName).append("(").append(foreignColumn.getName()).append(") ON DELETE CASCADE");
            }
            return sql.toString();
        }
    }
}
