package com.floyd.core.database;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Asserts the JDBC URL rules of {@link DatabaseManager} without a Bukkit runtime.
 *
 * @author floyd
 */
public class DatabaseManagerUrlTest {

    private static final String DATA_FOLDER = "plugins/Floyd";

    @Test
    public void testMySqlUrlWithoutProperties() {
        assertEquals("jdbc:mysql://127.0.0.1:3306/floyd_backpack",
                DatabaseManager.buildJdbcUrl(DatabaseType.MYSQL, "127.0.0.1", "3306", "floyd_backpack",
                        DATA_FOLDER, Map.of()));
    }

    @Test
    public void testMySqlUrlAppendsEncodedProperties() {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("useSSL", "false");
        properties.put("allowPublicKeyRetrieval", "true");

        assertEquals("jdbc:mysql://db:3306/floyd?useSSL=false&allowPublicKeyRetrieval=true",
                DatabaseManager.buildJdbcUrl(DatabaseType.MYSQL, "db", "3306", "floyd", DATA_FOLDER, properties));
    }

    @Test
    public void testPostgresUrlAppendsProperties() {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("sslmode", "require");

        assertEquals("jdbc:postgresql://db:5432/floyd?sslmode=require",
                DatabaseManager.buildJdbcUrl(DatabaseType.PGSQL, "db", "5432", "floyd", DATA_FOLDER, properties));
    }

    @Test
    public void testPropertyValuesArePercentEncoded() {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("a b", "x&y=z");

        assertEquals("jdbc:mysql://db:3306/floyd?a+b=x%26y%3Dz",
                DatabaseManager.buildJdbcUrl(DatabaseType.MYSQL, "db", "3306", "floyd", DATA_FOLDER, properties));
    }

    @Test
    public void testSqliteUrlIgnoresProperties() {
        assertEquals("jdbc:sqlite:" + DATA_FOLDER + "/floyd_backpack.db",
                DatabaseManager.buildJdbcUrl(DatabaseType.SQLITE, "db", "3306", "floyd_backpack",
                        DATA_FOLDER, Map.of("useSSL", "false")));
    }

    @Test
    public void testNullPropertiesProduceNoQueryString() {
        assertEquals("jdbc:mysql://db:3306/floyd",
                DatabaseManager.buildJdbcUrl(DatabaseType.MYSQL, "db", "3306", "floyd", DATA_FOLDER, null));
    }

    @Test
    public void testUnsupportedTypeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> DatabaseType.valueOf("ORACLE"));
    }
}
