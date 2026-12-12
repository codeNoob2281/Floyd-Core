package com.floyd.core.database;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Supplies JDBC connections and identifies the underlying database type.
 * <p>
 * The ORM layer never reads {@link DatabaseManager#instance} directly, so it can be
 * exercised in tests with any {@link javax.sql.DataSource}.
 *
 * @author floyd
 */
public interface ConnectionProvider {

    /**
     * Obtains a connection. The caller is responsible for closing it.
     *
     * @return a pooled or plain JDBC connection
     * @throws SQLException if the connection cannot be established
     */
    Connection getConnection() throws SQLException;

    /**
     * Returns the database type backing this provider.
     *
     * @return the database type
     */
    DatabaseType getType();
}
