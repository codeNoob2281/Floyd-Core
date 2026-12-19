package com.floyd.core.database.orm.session;

import com.floyd.core.database.orm.mapper.RowMapper;
import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;
import org.intellij.lang.annotations.Language;

import java.sql.Connection;
import java.util.List;
import java.util.Map;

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
     * Only a uniqueness conflict is skipped. A {@code NOT NULL}, foreign key or check violation,
     * a value that does not fit the column and a conversion error still fail on every dialect, so
     * a malformed entity is never dropped silently.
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
     * {@code IdStrategy.UUID} or {@code IdStrategy.ASSIGN_ID} when the key is needed afterwards.
     *
     * @param entities the entities, all of the same type
     * @param <T>      the entity type
     * @return the number of affected rows, where a driver reporting
     *         {@link java.sql.Statement#SUCCESS_NO_INFO} counts each batch entry as one row
     */
    <T> int batchInsert(List<T> entities);

    /**
     * Executes a raw SQL statement and returns the affected row count.
     * <p>
     * Use this for statements that do not return rows, such as {@code INSERT}, {@code UPDATE},
     * {@code DELETE} or DDL. The statement runs on the session connection, so it joins the
     * enclosing transaction instead of opening a new connection; in auto commit mode it commits
     * immediately. Parameters are bound by position through
     * {@link java.sql.PreparedStatement#setObject(int, Object)}, bypassing the ORM
     * {@code TypeHandlerRegistry}: only types the JDBC driver natively understands should be
     * passed, and complex types (for example {@code java.util.Date}, {@code Instant},
     * {@code LocalDateTime}, enums or custom objects) must be converted by the caller first.
     *
     * @param sql    the SQL statement, {@code ?} placeholders mark the parameters
     * @param params the parameters in placeholder order, may be omitted
     * @return the affected row count for DML; {@code 0} for DDL statements or when the driver
     *         reports no update count
     * @throws IllegalArgumentException when {@code sql} is null or blank
     */
    int execute(@Language("SQL") String sql, Object... params);

    /**
     * Executes a raw SQL query and maps every row through the given {@link RowMapper}.
     * <p>
     * Parameters are bound by position through
     * {@link java.sql.PreparedStatement#setObject(int, Object)}, bypassing the ORM
     * {@code TypeHandlerRegistry}: only types the JDBC driver natively understands should be
     * passed, and complex types (for example {@code java.util.Date}, {@code Instant},
     * {@code LocalDateTime}, enums or custom objects) must be converted by the caller first.
     *
     * @param sql       the SQL query, {@code ?} placeholders mark the parameters
     * @param rowMapper maps each row of the result set
     * @param params    the parameters in placeholder order, may be omitted
     * @param <T>       the row type
     * @return the mapped rows, never {@code null}
     */
    <T> List<T> query(@Language("SQL") String sql, RowMapper<T> rowMapper, Object... params);

    /**
     * Executes a raw SQL query and returns every row as a column label to value map.
     * <p>
     * Each row is a {@link java.util.LinkedHashMap} that preserves the column order of the
     * result set. A SQL {@code NULL} column is stored as a {@code null} value.
     * <p>
     * Parameters are bound by position through
     * {@link java.sql.PreparedStatement#setObject(int, Object)}, bypassing the ORM
     * {@code TypeHandlerRegistry}: only types the JDBC driver natively understands should be
     * passed, and complex types (for example {@code java.util.Date}, {@code Instant},
     * {@code LocalDateTime}, enums or custom objects) must be converted by the caller first.
     *
     * @param sql    the SQL query, {@code ?} placeholders mark the parameters
     * @param params the parameters in placeholder order, may be omitted
     * @return the rows, never {@code null}
     */
    List<Map<String, Object>> queryForList(@Language("SQL") String sql, Object... params);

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
