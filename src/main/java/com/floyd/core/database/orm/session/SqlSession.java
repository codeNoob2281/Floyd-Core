package com.floyd.core.database.orm.session;

import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;

import java.sql.Connection;
import java.util.List;

/**
 * A unit of work bound to a single JDBC connection.
 * <p>
 * A session is not thread safe and must be closed by the caller, preferably through
 * {@link TransactionTemplate#execute(TransactionCallback)}. Statements commit immediately when
 * the session was opened in auto commit mode.
 *
 * @author floyd
 */
public interface SqlSession extends AutoCloseable {

    /**
     * Loads an entity by primary key.
     *
     * @param type the entity class
     * @param id   the primary key value
     * @param <T>  the entity type
     * @return the entity, or {@code null} when absent
     */
    <T> T selectById(Class<T> type, Object id);

    /**
     * Loads at most one entity. The statement stops after two rows, so a duplicate is detected
     * without loading the whole result set.
     *
     * @param type      the entity class
     * @param condition the filter, may be {@code null}
     * @param <T>       the entity type
     * @return the entity, or {@code null} when nothing matches
     * @throws com.floyd.core.database.orm.exception.OrmException if more than one row matches
     */
    <T> T selectOne(Class<T> type, Condition<T> condition);

    /**
     * Loads every matching entity.
     *
     * @param type      the entity class
     * @param condition the filter, may be {@code null}
     * @param <T>       the entity type
     * @return the matching entities, never {@code null}
     */
    <T> List<T> selectList(Class<T> type, Condition<T> condition);

    /**
     * Loads every matching entity in the given order.
     *
     * @param type      the entity class
     * @param condition the filter, may be {@code null}
     * @param sort      the ordering, may be {@code null}
     * @param <T>       the entity type
     * @return the matching entities, never {@code null}
     */
    <T> List<T> selectList(Class<T> type, Condition<T> condition, Sort<T> sort);

    /**
     * Counts the matching rows.
     *
     * @param type      the entity class
     * @param condition the filter, may be {@code null}
     * @param <T>       the entity type
     * @return the row count
     */
    <T> long count(Class<T> type, Condition<T> condition);

    /**
     * Inserts an entity and fills its primary key when the ORM generates it.
     *
     * @param entity the entity
     * @param <T>    the entity type
     * @return the same entity, mutated with the generated key
     */
    <T> T insert(T entity);

    /**
     * Inserts an entity, silently skipping it when a row with the same unique key already exists.
     * <p>
     * The conflicting row is never overwritten. Auto generated keys are not read back, so an
     * entity using {@code IdStrategy.AUTO} keeps a {@code null} id after the call.
     * <p>
     * PostgreSQL and SQLite only swallow unique key conflicts ({@code ON CONFLICT DO NOTHING}).
     * MySQL uses {@code INSERT IGNORE}, which also downgrades data truncation, {@code NOT NULL}
     * violations and conversion errors to warnings and drops the row: on MySQL a malformed
     * entity is skipped as silently as a duplicate.
     *
     * @param entity the entity
     * @param <T>    the entity type
     * @return the same entity
     */
    <T> T insertIgnore(T entity);

    /**
     * Updates every updatable column of an entity by primary key.
     *
     * @param entity the entity, its primary key must be set
     * @param <T>    the entity type
     * @return the number of affected rows, {@code 0} when the row is gone
     */
    <T> int updateById(T entity);

    /**
     * Updates only the fields that are not {@code null} by primary key.
     * <p>
     * Primitive fields can never be {@code null}, so they are always written; use wrapper types
     * when a field must be left untouched. Fields left {@code null} keep their stored value, which
     * makes this the safe choice when several callers update different columns of the same row.
     *
     * @param entity the entity, its primary key must be set
     * @param <T>    the entity type
     * @return the number of affected rows, {@code 0} when there is nothing to write
     */
    <T> int updateSelective(T entity);

    /**
     * Deletes an entity by primary key.
     *
     * @param type the entity class
     * @param id   the primary key value
     * @param <T>  the entity type
     * @return the number of affected rows
     */
    <T> int deleteById(Class<T> type, Object id);

    /**
     * Deletes every matching row. An empty condition is rejected, and so is an empty
     * {@code NOT IN}, because either would match every row.
     *
     * @param type      the entity class
     * @param condition the filter
     * @param <T>       the entity type
     * @return the number of affected rows
     */
    <T> int delete(Class<T> type, Condition<T> condition);

    /**
     * Inserts entities in batches using a single statement.
     * <p>
     * In auto commit mode the whole batch runs inside one transaction, so it is atomic and avoids
     * one commit per row (on SQLite that difference is two orders of magnitude). Inside an
     * existing transaction it simply joins it. Any failure, including a runtime exception raised
     * while a value is converted, rolls the whole batch back.
     * <p>
     * Auto generated keys are not read back in batch mode; assign the key beforehand with
     * {@code IdStrategy.UUID} or {@code IdStrategy.SNOWFLAKE} when the key is needed afterwards.
     *
     * @param entities the entities, all of the same type
     * @param <T>      the entity type
     * @return the number of affected rows, where a driver reporting
     *         {@link java.sql.Statement#SUCCESS_NO_INFO} counts each batch entry as one row
     */
    <T> int batchInsert(List<T> entities);

    /**
     * Inserts an entity, or updates it when the primary key already exists.
     *
     * @param entity the entity, its primary key must be assigned by the caller or the ORM
     * @param <T>    the entity type
     * @return the same entity
     */
    <T> T upsert(T entity);

    /**
     * Commits the current transaction.
     *
     * @throws com.floyd.core.database.orm.exception.OrmException when the session is in auto
     *                                                             commit mode or the driver fails
     */
    void commit();

    /**
     * Rolls the current transaction back.
     *
     * @throws com.floyd.core.database.orm.exception.OrmException when the session is in auto
     *                                                             commit mode or the driver fails
     */
    void rollback();

    /**
     * Returns the underlying connection. The escape hatch for raw JDBC, the caller must not
     * close or commit it.
     *
     * @return the session connection
     */
    Connection connection();

    /**
     * Returns whether the session was closed.
     *
     * @return {@code true} once closed
     */
    boolean isClosed();

    /**
     * Closes the session, rolling back uncommitted work and returning the connection to the pool.
     */
    @Override
    void close();
}
