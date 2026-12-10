package com.floyd.core.database.orm.session;

/**
 * Work executed inside a transaction.
 *
 * @param <R> the returned type
 * @author floyd
 */
@FunctionalInterface
public interface TransactionCallback<R> {

    /**
     * Runs the work. Throwing anything rolls the transaction back.
     *
     * @param session the session bound to the transaction, do not close it
     * @return the work result
     */
    R doInTransaction(SqlSession session);

    /**
     * Convenience callback for work that only runs statements.
     *
     * @param action the work
     * @return a callback returning {@code null}
     */
    static TransactionCallback<Void> of(Action action) {
        return session -> {
            action.run(session);
            return null;
        };
    }

    /**
     * Work that does not produce a value.
     */
    @FunctionalInterface
    interface Action {

        /**
         * Runs the work.
         *
         * @param session the session bound to the transaction
         */
        void run(SqlSession session);
    }
}
