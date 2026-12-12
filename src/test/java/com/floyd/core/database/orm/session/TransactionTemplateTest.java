package com.floyd.core.database.orm.session;

import com.floyd.core.database.ConnectionProvider;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.orm.exception.OrmException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Savepoint;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * @author floyd
 */
public class TransactionTemplateTest {

    private final Connection connection = mock(Connection.class);
    private TransactionTemplate transactions;

    @BeforeEach
    public void setUp() throws SQLException {
        ConnectionProvider provider = mock(ConnectionProvider.class);
        when(provider.getType()).thenReturn(DatabaseType.MYSQL);
        when(provider.getConnection()).thenReturn(connection);
        transactions = new SqlSessionFactory(provider).transactionTemplate();
    }

    @Test
    public void testExecute_CommitsAndClosesTheConnection() throws SQLException {
        String result = transactions.execute(session -> "done");

        assertEquals("done", result);
        verify(connection).setAutoCommit(false);
        verify(connection).commit();
        verify(connection).close();
        verify(connection, never()).rollback();
    }

    @Test
    public void testExecute_RollsBackWhenTheCallbackThrows() throws SQLException {
        IllegalStateException failure = new IllegalStateException("boom");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> transactions.execute(session -> {
                    throw failure;
                }));

        assertEquals(failure, thrown);
        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection).close();
    }

    @Test
    public void testExecute_ClosesTheConnectionEvenWhenCommittingFails() throws SQLException {
        when(connection.getAutoCommit()).thenReturn(false);
        org.mockito.Mockito.doThrow(new SQLException("commit failed")).when(connection).commit();

        assertThrows(OrmException.class, () -> transactions.execute(session -> "done"));

        verify(connection).close();
    }

    @Test
    public void testExecute_RejectsNullCallback() {
        assertThrows(IllegalArgumentException.class, () -> transactions.execute(null));
    }

    @Test
    public void testInTransaction_ReflectsTheCurrentThread() {
        assertFalse(transactions.inTransaction());

        transactions.execute(session -> {
            assertTrue(transactions.inTransaction());
            return null;
        });

        assertFalse(transactions.inTransaction());
    }

    @Test
    public void testNestedExecute_ReusesTheOuterTransactionThroughASavepoint() throws SQLException {
        Savepoint savepoint = mock(Savepoint.class);
        when(connection.setSavepoint()).thenReturn(savepoint);

        transactions.execute(outer -> {
            transactions.execute(inner -> "inner");
            return "outer";
        });

        verify(connection, times(1)).commit();
        verify(connection).setSavepoint();
        verify(connection).releaseSavepoint(savepoint);
        verify(connection, times(1)).close();
    }

    @Test
    public void testNestedExecute_RollsBackToTheSavepointWhenTheInnerBlockFails() throws SQLException {
        Savepoint savepoint = mock(Savepoint.class);
        when(connection.setSavepoint()).thenReturn(savepoint);

        transactions.execute(outer -> {
            try {
                transactions.execute(inner -> {
                    throw new IllegalStateException("inner");
                });
            } catch (IllegalStateException ignored) {
                // The outer transaction keeps going
            }
            return null;
        });

        verify(connection).rollback(savepoint);
        verify(connection).commit();
        verify(connection, never()).releaseSavepoint(savepoint);
    }

    @Test
    public void testRun_ExecutesTheAction() {
        boolean[] executed = {false};

        transactions.run(session -> executed[0] = true);

        assertTrue(executed[0]);
    }

    @Test
    public void testOpenSession_DefaultsToAutoCommit() throws SQLException {
        ConnectionProvider provider = mock(ConnectionProvider.class);
        when(provider.getType()).thenReturn(DatabaseType.MYSQL);
        when(provider.getConnection()).thenReturn(connection);
        SqlSessionFactory factory = new SqlSessionFactory(provider);

        try (SqlSession session = factory.openSession()) {
            assertFalse(session.isClosed());
        }

        verify(connection).setAutoCommit(true);
        verify(connection).close();
    }

    @Test
    public void testOpenSession_ClosesTheConnectionWhenItCannotBeConfigured() throws SQLException {
        ConnectionProvider provider = mock(ConnectionProvider.class);
        when(provider.getType()).thenReturn(DatabaseType.MYSQL);
        when(provider.getConnection()).thenReturn(connection);
        org.mockito.Mockito.doThrow(new SQLException("closed pool")).when(connection).setAutoCommit(anyBoolean());
        SqlSessionFactory factory = new SqlSessionFactory(provider);

        assertThrows(OrmException.class, factory::openSession);

        verify(connection).close();
    }
}
