package com.floyd.core.database.orm.dialect;

import com.floyd.core.database.DatabaseType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class SqlDialectTest {

    @Test
    public void testQuote_UsesDialectSpecificQuoteChar() {
        assertEquals("`level`", SqlDialects.of(DatabaseType.MYSQL).quote("level"));
        assertEquals("\"level\"", SqlDialects.of(DatabaseType.PGSQL).quote("level"));
        assertEquals("\"level\"", SqlDialects.of(DatabaseType.SQLITE).quote("level"));
    }

    @Test
    public void testQuote_EscapesEmbeddedQuoteChar() {
        assertEquals("`we``ird`", SqlDialects.of(DatabaseType.MYSQL).quote("we`ird"));
        assertEquals("\"we\"\"ird\"", SqlDialects.of(DatabaseType.PGSQL).quote("we\"ird"));
        assertEquals("\"we\"\"ird\"", SqlDialects.of(DatabaseType.SQLITE).quote("we\"ird"));
    }

    @Test
    public void testType_ReturnsConfiguredType() {
        assertEquals(DatabaseType.MYSQL, SqlDialects.of(DatabaseType.MYSQL).type());
        assertEquals(DatabaseType.PGSQL, SqlDialects.of(DatabaseType.PGSQL).type());
        assertEquals(DatabaseType.SQLITE, SqlDialects.of(DatabaseType.SQLITE).type());
    }

    @Test
    public void testUpsertSuffix_MySqlUsesOnDuplicateKeyUpdate() {
        String suffix = SqlDialects.of(DatabaseType.MYSQL)
                .upsertSuffix(List.of("id"), List.of("level", "name"));
        assertEquals(" ON DUPLICATE KEY UPDATE `level` = VALUES(`level`), `name` = VALUES(`name`)", suffix);
    }

    @Test
    public void testUpsertSuffix_PostgresUsesOnConflict() {
        String suffix = SqlDialects.of(DatabaseType.PGSQL)
                .upsertSuffix(List.of("id"), List.of("level", "name"));
        assertEquals(" ON CONFLICT (\"id\") DO UPDATE SET \"level\" = EXCLUDED.\"level\", \"name\" = EXCLUDED.\"name\"",
                suffix);
    }

    @Test
    public void testUpsertSuffix_SqliteUsesOnConflict() {
        String suffix = SqlDialects.of(DatabaseType.SQLITE)
                .upsertSuffix(List.of("id"), List.of("level"));
        assertEquals(" ON CONFLICT (\"id\") DO UPDATE SET \"level\" = EXCLUDED.\"level\"", suffix);
    }

    @Test
    public void testUpsertSuffix_RejectsEmptyUpdateColumns() {
        assertThrows(IllegalArgumentException.class,
                () -> SqlDialects.of(DatabaseType.MYSQL).upsertSuffix(List.of("id"), List.of()));
    }

    @Test
    public void testDefaultValuesInsert_MatchesDialectSyntax() {
        assertEquals("INSERT INTO `t` () VALUES ()",
                SqlDialects.of(DatabaseType.MYSQL).defaultValuesInsert("`t`"));
        assertEquals("INSERT INTO \"t\" DEFAULT VALUES",
                SqlDialects.of(DatabaseType.PGSQL).defaultValuesInsert("\"t\""));
        assertEquals("INSERT INTO \"t\" DEFAULT VALUES",
                SqlDialects.of(DatabaseType.SQLITE).defaultValuesInsert("\"t\""));
    }

    @Test
    public void testBindBoolean_UsesNumericLiteralForMySqlAndSqlite() {
        assertEquals(1, SqlDialects.of(DatabaseType.MYSQL).bindBoolean(true));
        assertEquals(0, SqlDialects.of(DatabaseType.MYSQL).bindBoolean(false));
        assertEquals(1, SqlDialects.of(DatabaseType.SQLITE).bindBoolean(true));
        assertEquals(true, SqlDialects.of(DatabaseType.PGSQL).bindBoolean(true));
        assertEquals(false, SqlDialects.of(DatabaseType.PGSQL).bindBoolean(false));
    }

    @Test
    public void testMaxParameters_ReturnsDialectLimit() {
        assertEquals(999, SqlDialects.of(DatabaseType.SQLITE).maxParameters());
        assertEquals(65535, SqlDialects.of(DatabaseType.MYSQL).maxParameters());
        assertEquals(65535, SqlDialects.of(DatabaseType.PGSQL).maxParameters());
    }

    @Test
    public void testSqlAndParams_KeepsDefensiveCopyOfParams() {
        Object[] params = {1, "a"};
        SqlAndParams sqlAndParams = new SqlAndParams("SELECT ?", params);
        params[0] = 2;

        assertEquals("SELECT ?", sqlAndParams.sql());
        assertEquals(1, sqlAndParams.params()[0]);
        assertEquals("a", sqlAndParams.params()[1]);
    }

    @Test
    public void testSupportsGetGeneratedKeys_OnlySqliteOptsOut() {
        assertTrue(SqlDialects.of(DatabaseType.MYSQL).supportsGetGeneratedKeys());
        assertTrue(SqlDialects.of(DatabaseType.PGSQL).supportsGetGeneratedKeys());
        assertFalse(SqlDialects.of(DatabaseType.SQLITE).supportsGetGeneratedKeys());
    }

    @Test
    public void testGeneratedKeyReturning_IsSqliteOnly() {
        assertEquals(" RETURNING \"id\"",
                SqlDialects.of(DatabaseType.SQLITE).generatedKeyReturning("\"id\""));
        assertThrows(UnsupportedOperationException.class,
                () -> SqlDialects.of(DatabaseType.MYSQL).generatedKeyReturning("`id`"));
    }

    @Test
    public void testInsertIgnore_MySqlUsesTheIgnoreKeyword() {
        assertEquals("INSERT IGNORE INTO `t` (`a`) VALUES (?)",
                SqlDialects.of(DatabaseType.MYSQL).insertIgnore("INSERT INTO `t` (`a`) VALUES (?)"));
    }

    @Test
    public void testInsertIgnore_PostgresAndSqliteAppendDoNothing() {
        assertEquals("INSERT INTO \"t\" (\"a\") VALUES (?) ON CONFLICT DO NOTHING",
                SqlDialects.of(DatabaseType.PGSQL).insertIgnore("INSERT INTO \"t\" (\"a\") VALUES (?)"));
        assertEquals("INSERT INTO \"t\" (\"a\") VALUES (?) ON CONFLICT DO NOTHING",
                SqlDialects.of(DatabaseType.SQLITE).insertIgnore("INSERT INTO \"t\" (\"a\") VALUES (?)"));
    }

    @Test
    public void testInsertIgnore_MySqlRejectsUnexpectedStatement() {
        assertThrows(IllegalArgumentException.class,
                () -> SqlDialects.of(DatabaseType.MYSQL).insertIgnore("REPLACE INTO `t` VALUES (?)"));
    }
}
