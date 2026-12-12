package com.floyd.core.database.syntax.table;

import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.fields.Field;
import com.floyd.core.database.syntax.Syntax;
import com.floyd.core.logging.ConsoleLoggerFactory;
import com.floyd.core.logging.Logger;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public abstract class Create implements Syntax {

    private static final Logger logger = ConsoleLoggerFactory.get(Create.class);

    protected String tableName;
    protected DatabaseType databaseType;
    protected List<Column> columns = new ArrayList<>();

    public static Create create() {
        return create(DatabaseManager.instance.getType());
    }

    /**
     * Builds a DDL statement for an explicit database type, without touching the
     * {@code DatabaseManager} singleton.
     * <p>
     * The switch is exhaustive on purpose: a new {@code DatabaseType} constant breaks the build
     * here instead of silently falling through to a runtime exception.
     *
     * @param type target database type
     * @return a DDL builder rendering for the given dialect
     */
    public static Create create(DatabaseType type) {
        Create create = switch (type) {
            case PGSQL, SQLITE -> new pgsql_sqlite_impl();
            case MYSQL -> new mysql_impl();
        };
        create.databaseType = type;
        return create;
    }

    private Create() {
    }

    public Create table(String tableName) {
        this.tableName = tableName;
        return this;
    }

    public Create column(Column column) {
        this.columns.add(column);
        return this;
    }

    /**
     * Adds a column definition rendered for this statement's database type.
     *
     * @param field the column field
     * @return the added column, so modifiers such as {@code primary()} can be chained
     */
    public Column column(Field<?> field) {
        Column column = Column.of(field, databaseType);
        this.columns.add(column);
        return column;
    }

    public void execute() throws SQLException {
        try (Connection connection = DatabaseManager.instance.getConnection()) {
            execute(connection);
        }
    }

    /**
     * Executes the generated DDL on the given connection, which stays open and owned by the caller.
     *
     * @param connection connection to run the statement on
     * @throws SQLException when the statement cannot be executed
     */
    public void execute(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(getSql());
        } catch (SQLException e) {
            logger.error("SQL: {}", getSql());
            logger.error("执行SQL异常", e);
            throw new SQLException("Error executing CREATE TABLE statement: " + getSql(), e);
        }
    }

    @Override
    public String getSql() {
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS " + tableName + " (");
        for (int i = 0; i < columns.size(); i++) {
            Column column = columns.get(i);
            sql.append(column.getSql());
            if (i < columns.size() - 1) {
                sql.append(", ");
            }
        }
        sql.append(")");
        return sql.toString();
    }

    private static class pgsql_sqlite_impl extends Create {
        @Override
        public String getSql() {
            return super.getSql();
        }
    }

    private static class mysql_impl extends Create {
        @Override
        public String getSql() {
            return super.getSql() + " ENGINE=InnoDB";
        }
    }
}
