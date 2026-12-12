package com.floyd.core.database;

import com.floyd.core.BaseTest;
import com.floyd.core.FloydPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies with a real SQLite driver that the pragmas reach every pooled connection, not just the
 * first one a reconnect grabbed.
 *
 * @author floyd
 */
public class DatabaseManagerSqliteTest extends BaseTest {

    @TempDir
    Path tempDir;

    @Test
    public void testPragmasAreAppliedToEveryPooledConnection() throws SQLException {
        DatabaseManager manager = manager(3);
        try {
            try (Connection first = manager.getConnection()) {
                assertEquals(5000, pragmaInt(first, "busy_timeout"));
                assertEquals(1, pragmaInt(first, "synchronous"), "synchronous=NORMAL is 1");
                assertEquals("wal", pragmaText(first, "journal_mode").toLowerCase(Locale.ROOT));

                // Held open at the same time as the first, so this is a second physical connection
                try (Connection second = manager.getConnection()) {
                    assertEquals(5000, pragmaInt(second, "busy_timeout"));
                    assertEquals(1, pragmaInt(second, "synchronous"));
                }
            }
        } finally {
            manager.close();
        }
    }

    private DatabaseManager manager(int poolSize) {
        FloydPlugin plugin = mock(FloydPlugin.class);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        return new DatabaseManager(plugin, "SQLITE", "127.0.0.1", "3306", "pragma-test", "", "",
                poolSize, Map.of());
    }

    private static int pragmaInt(Connection connection, String pragma) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA " + pragma)) {
            return result.next() ? result.getInt(1) : -1;
        }
    }

    private static String pragmaText(Connection connection, String pragma) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA " + pragma)) {
            return result.next() ? result.getString(1) : null;
        }
    }
}
