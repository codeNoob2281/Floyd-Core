package com.floyd.core.database;

import com.floyd.core.FloydPlugin;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Asserts the JDBC URL rules and the connection property mapping of {@link DatabaseManager} without
 * a Bukkit runtime or a database driver on the classpath.
 *
 * @author floyd
 */
public class DatabaseManagerUrlTest {

    private static final String DATA_FOLDER = "plugins/Floyd";

    @Test
    public void testMySqlUrl() {
        assertEquals("jdbc:mysql://127.0.0.1:3306/floyd_backpack",
                DatabaseManager.buildJdbcUrl(DatabaseType.MYSQL, "127.0.0.1", "3306", "floyd_backpack",
                        DATA_FOLDER));
    }

    @Test
    public void testPostgresUrl() {
        assertEquals("jdbc:postgresql://db:5432/floyd",
                DatabaseManager.buildJdbcUrl(DatabaseType.PGSQL, "db", "5432", "floyd", DATA_FOLDER));
    }

    @Test
    public void testSqliteUrl() {
        assertEquals("jdbc:sqlite:" + DATA_FOLDER + "/floyd_backpack.db",
                DatabaseManager.buildJdbcUrl(DatabaseType.SQLITE, "db", "3306", "floyd_backpack", DATA_FOLDER));
    }

    @Test
    public void testExtraPropertiesBecomeDriverProperties() {
        // Values are handed over as driver properties, never percent encoded into the URL
        Properties properties = DatabaseManager.toDataSourceProperties(DatabaseType.MYSQL,
                Map.of("sslMode", "DISABLED", "allowPublicKeyRetrieval", "true"));

        assertEquals("DISABLED", properties.getProperty("sslMode"));
        assertEquals("true", properties.getProperty("allowPublicKeyRetrieval"));
    }

    @Test
    public void testSqliteIgnoresCallerPropertiesAndAddsThePragmas() {
        Properties properties = DatabaseManager.toDataSourceProperties(DatabaseType.SQLITE,
                Map.of("sslMode", "DISABLED"));

        assertEquals("WAL", properties.getProperty("journal_mode"));
        assertEquals("5000", properties.getProperty("busy_timeout"));
        assertEquals("NORMAL", properties.getProperty("synchronous"));
        assertNull(properties.getProperty("sslMode"));
    }

    @Test
    public void testUnsupportedTypeIsRejectedWithAnExplanatoryMessage() {
        FloydPlugin plugin = mock(FloydPlugin.class);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new DatabaseManager(plugin, "ORACLE", "127.0.0.1", "3306", "floyd", "user", "pass"));
        assertTrue(exception.getMessage().contains("Unsupported database type: ORACLE"));
    }
}
