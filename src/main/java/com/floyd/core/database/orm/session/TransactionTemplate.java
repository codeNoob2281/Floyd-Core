package com.floyd.core.database.orm.session;

import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.logging.ConsoleLoggerFactory;
import com.floyd.core.logging.Logger;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;

/**
 * Runs work inside a transaction: one session and one connection per thread, committed on
 * success and rolled back on any throwable.
 * <p>
 * Nested calls reuse the outer transaction and only create a savepoint, so a failing inner block
 * can be rolled back without discarding the outer work:
 * <pre>
 *     transactions.execute(session -&gt; {
 *         session.insert(first);
 *         try {
 *             transactions.execute(inner -&gt; inner.insert(second)); // rolled back on failure
 *         } catch (RuntimeException ignored) {
 *             // first is still committed
 *         }
 *         return null;
 *     });
 * </pre>
 * The transaction is bound to the calling thread. Async tasks started inside a transaction do
 * not share it and must open their own.
 *
 * @author floyd
 */
public final class TransactionTemplate {

    private static final Logger logger = ConsoleLoggerFactory.get(TransactionTemplate.class);

    private final SqlSessionFactory sessionFactory;
    private final ThreadLocal<SqlSession> currentSession = new ThreadLocal<>();

    TransactionTemplate(SqlSessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    /**
     * Runs the callback inside a transaction.
     *
     * @param callback the work
     * @param <R>      the returned type
     * @return the callback result
     * @throws OrmException if the transaction cannot be started, committed or rolled back
     */
    public <R> R execute(TransactionCallback<R> callback) {
        if (callback == null) {
            throw new IllegalArgumentException("Transaction callback must not be null");
        }
        SqlSession outer = currentSession.get();
        if (outer != null) {
            return executeNested(outer, callback);
        }
        try (SqlSession session = sessionFactory.openSession(false)) {
            currentSession.set(session);
            try {
                R result = callback.doInTransaction(session);
                session.commit();
                return result;
            } catch (RuntimeException | Error e) {
                rollbackQuietly(session, e);
                throw e;
            } finally {
                currentSession.remove();
            }
        }
    }

    /**
     * Runs work that does not produce a value inside a transaction.
     *
     * @param action the work
     */
    public void run(TransactionCallback.Action action) {
        execute(TransactionCallback.of(action));
    }

    /**
     * Returns whether the calling thread is already inside a transaction of this template.
     *
     * @return {@code true} inside a transaction
     */
    public boolean inTransaction() {
        return currentSession.get() != null;
    }

    private <R> R executeNested(SqlSession session, TransactionCallback<R> callback) {
        Connection connection = session.connection();
        Savepoint savepoint;
        try {
            savepoint = connection.setSavepoint();
        } catch (SQLException e) {
            throw new OrmException("Failed to create a savepoint for the nested transaction", e);
        }
        try {
            R result = callback.doInTransaction(session);
            releaseQuietly(connection, savepoint);
            return result;
        } catch (RuntimeException | Error e) {
            try {
                connection.rollback(savepoint);
            } catch (SQLException rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw e;
        }
    }

    private void rollbackQuietly(SqlSession session, Throwable failure) {
        try {
            session.rollback();
        } catch (RuntimeException rollbackFailure) {
            logger.error("Failed to roll back the transaction", rollbackFailure);
            failure.addSuppressed(rollbackFailure);
        }
    }

    private void releaseQuietly(Connection connection, Savepoint savepoint) {
        try {
            connection.releaseSavepoint(savepoint);
        } catch (SQLException ignored) {
            // Some drivers do not support releasing savepoints, the transaction is still valid
        }
    }
}
