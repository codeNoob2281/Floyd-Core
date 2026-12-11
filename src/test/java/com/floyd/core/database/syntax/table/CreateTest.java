package com.floyd.core.database.syntax.table;

import com.floyd.core.BaseTest;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.fields.FieldInteger;
import com.floyd.core.database.fields.FieldLong;
import com.floyd.core.database.fields.FieldString;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the DDL builder works with an explicit {@link DatabaseType} instead of the
 * {@code DatabaseManager} singleton, so it can be used outside a Bukkit runtime.
 *
 * @author floyd
 */
@ExtendWith(MockitoExtension.class)
public class CreateTest extends BaseTest {

    @Mock
    private Connection connection;

    @Mock
    private Statement statement;

    @Test
    public void testCreate_Sqlite_BuildsColumnModifiers() {
        Create create = Create.create(DatabaseType.SQLITE).table("player_backpack");
        create.column(new FieldInteger("id")).primary().serial();

        assertEquals("CREATE TABLE IF NOT EXISTS player_backpack (id INTEGER PRIMARY KEY AUTOINCREMENT)",
                create.getSql());
    }

    @Test
    public void testCreate_MySql_AppendsEngine() {
        Create create = Create.create(DatabaseType.MYSQL).table("player_backpack");
        create.column(new FieldLong("id")).primary().serial();

        assertEquals("CREATE TABLE IF NOT EXISTS player_backpack (id BIGINT PRIMARY KEY AUTO_INCREMENT)"
                + " ENGINE=InnoDB", create.getSql());
    }

    @Test
    public void testCreate_Postgres_UsesSerialAndTypePerDialect() {
        Create create = Create.create(DatabaseType.PGSQL).table("player_home");
        create.column(new FieldLong("id")).serial().primary();
        create.column(new FieldString("owner")).notNull();

        assertEquals("CREATE TABLE IF NOT EXISTS player_home (id SERIAL PRIMARY KEY, owner TEXT NOT NULL)",
                create.getSql());
    }

    @Test
    public void testCreate_MultipleColumns_JoinedByComma() {
        Create create = Create.create(DatabaseType.SQLITE).table("t");
        create.column(new FieldString("name")).notNull().unique().defaultSqlVal("'Steve'");
        create.column(new FieldLong("level")).notNull();

        assertEquals("CREATE TABLE IF NOT EXISTS t (name TEXT NOT NULL UNIQUE DEFAULT 'Steve', level BIGINT NOT NULL)",
                create.getSql());
    }

    @Test
    public void testColumnOf_ExplicitType_UsesThatDialect() {
        assertEquals("name VARCHAR(255)", Column.of(new FieldString("name"), DatabaseType.MYSQL).getSql());
        assertEquals("name TEXT", Column.of(new FieldString("name"), DatabaseType.SQLITE).getSql());
        assertEquals("name TEXT", Column.of(new FieldString("name"), DatabaseType.PGSQL).getSql());
    }

    @Test
    public void testExecute_GivenConnection_RunsDdlAndKeepsConnectionOpen() throws SQLException {
        Create create = Create.create(DatabaseType.SQLITE).table("player_home");
        create.column(new FieldInteger("id")).primary();
        when(connection.createStatement()).thenReturn(statement);

        create.execute(connection);

        verify(statement).executeUpdate("CREATE TABLE IF NOT EXISTS player_home (id INTEGER PRIMARY KEY)");
        verify(statement).close();
        verify(connection, never()).close();
    }

    @Test
    public void testExecute_GivenConnection_WrapsSqlException() throws SQLException {
        Create create = Create.create(DatabaseType.SQLITE).table("player_home");
        when(connection.createStatement()).thenThrow(new SQLException("boom"));

        silently(() -> {
            SQLException thrown = assertThrows(SQLException.class, () -> create.execute(connection));

            assertEquals("Error executing CREATE TABLE statement: CREATE TABLE IF NOT EXISTS player_home ()",
                    thrown.getMessage());
        });
    }
}
