package com.floyd.core.database.orm.session;

import com.floyd.core.database.orm.dialect.SqlAndParams;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.database.orm.id.IdGenerator;
import com.floyd.core.database.orm.mapper.EntityRowMapper;
import com.floyd.core.database.orm.mapper.RowMapper;
import com.floyd.core.database.orm.meta.ColumnMeta;
import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;
import com.floyd.core.database.orm.sql.InsertPlan;
import com.floyd.core.database.orm.sql.SqlGenerator;
import com.floyd.core.database.orm.sql.UpdatePlan;
import com.floyd.core.database.orm.type.TypeHandler;
import com.floyd.core.logging.ConsoleLoggerFactory;
import com.floyd.core.logging.Logger;
import org.intellij.lang.annotations.Language;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Default {@link SqlSession}: prepares statements, binds values through the entity metadata and
 * maps rows back into entities.
 *
 * @author floyd
 */
public final class DefaultSqlSession implements SqlSession {

    private static final Logger logger = ConsoleLoggerFactory.get(DefaultSqlSession.class);

    private final Connection connection;
    private final SqlDialect dialect;
    private final EntityMetaRegistry metaRegistry;
    private final IdGenerator<UUID> uuidIdGenerator;
    private final IdGenerator<Long> assignIdGenerator;
    private final int batchSize;

    private boolean closed;
    private boolean transactionCompleted;

    /**
     * Version bumps raised inside a transaction, keyed by entity identity. The in-memory version is
     * only written once the transaction commits, so a rollback never leaves the entity ahead of the
     * stored row. Values are held per entity so saving the same instance twice inside one
     * transaction keeps using the pending version instead of the stale field.
     */
    private final Map<Object, PendingVersionBump> pendingVersionBumps = new IdentityHashMap<>();

    DefaultSqlSession(Connection connection,
                      SqlDialect dialect,
                      EntityMetaRegistry metaRegistry,
                      IdGenerator<UUID> uuidIdGenerator,
                      IdGenerator<Long> assignIdGenerator,
                      int batchSize) {
        this.connection = connection;
        this.dialect = dialect;
        this.metaRegistry = metaRegistry;
        this.uuidIdGenerator = uuidIdGenerator;
        this.assignIdGenerator = assignIdGenerator;
        this.batchSize = batchSize;
    }

    @Override
    public <T> T selectById(Class<T> type, Object id) {
        EntityMeta<T> meta = metaRegistry.require(type);
        SqlAndParams sql = SqlGenerator.selectById(meta, dialect);
        try (PreparedStatement statement = connection.prepareStatement(sql.sql())) {
            bind(meta.idColumn(), statement, 1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                EntityRowMapper<T> mapper = new EntityRowMapper<>(meta);
                if (!resultSet.next()) {
                    return null;
                }
                return mapper.map(resultSet, mapper.resolveIndexes(resultSet));
            }
        } catch (SQLException e) {
            throw failure("selectById", sql, e);
        }
    }

    @Override
    public <T> T selectOne(Class<T> type, Condition<T> condition) {
        EntityMeta<T> meta = metaRegistry.require(type);
        SqlAndParams sql = SqlGenerator.selectOne(meta, condition, dialect);
        try (PreparedStatement statement = connection.prepareStatement(sql.sql())) {
            bindParams(statement, sql.params());
            try (ResultSet resultSet = statement.executeQuery()) {
                EntityRowMapper<T> mapper = new EntityRowMapper<>(meta);
                int[] indexes = null;
                T match = null;
                int rows = 0;
                while (resultSet.next()) {
                    if (indexes == null) {
                        indexes = mapper.resolveIndexes(resultSet);
                    }
                    if (rows == 0) {
                        match = mapper.map(resultSet, indexes);
                    }
                    rows++;
                    if (rows > 1) {
                        throw new OrmException("Expected at most one row for entity " + type.getName()
                                + " but found more than one");
                    }
                }
                return match;
            }
        } catch (SQLException e) {
            throw failure("selectOne", sql, e);
        }
    }

    @Override
    public <T> List<T> selectList(Class<T> type, Condition<T> condition) {
        return selectList(type, condition, null);
    }

    @Override
    public <T> List<T> selectList(Class<T> type, Condition<T> condition, Sort<T> sort) {
        EntityMeta<T> meta = metaRegistry.require(type);
        SqlAndParams sql = SqlGenerator.select(meta, condition, sort, dialect);
        try (PreparedStatement statement = connection.prepareStatement(sql.sql())) {
            bindParams(statement, sql.params());
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapAll(meta, resultSet);
            }
        } catch (SQLException e) {
            throw failure("selectList", sql, e);
        }
    }

    @Override
    public <T> long count(Class<T> type, Condition<T> condition) {
        EntityMeta<T> meta = metaRegistry.require(type);
        SqlAndParams sql = SqlGenerator.count(meta, condition, dialect);
        try (PreparedStatement statement = connection.prepareStatement(sql.sql())) {
            bindParams(statement, sql.params());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw failure("count", sql, e);
        }
    }

    @Override
    public <T> T insert(T entity) {
        EntityMeta<T> meta = metaOf(entity);
        assignId(meta, entity);
        requireInitialVersion(meta, entity);
        InsertPlan plan = SqlGenerator.insert(meta, dialect);
        boolean generated = meta.idColumn().isDatabaseGenerated();
        boolean viaReturning = generated && !dialect.supportsGetGeneratedKeys();
        String sql = viaReturning
                ? plan.sql() + dialect.generatedKeyReturning(dialect.quote(meta.idColumn().columnName()))
                : plan.sql();
        try (PreparedStatement statement = generated && !viaReturning
                ? connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
                : connection.prepareStatement(sql)) {
            bindColumns(statement, plan.columns(), entity);
            if (viaReturning) {
                readReturnedKey(meta, entity, statement);
            } else {
                statement.executeUpdate();
                if (generated) {
                    readGeneratedKey(meta, entity, statement);
                }
            }
            return entity;
        } catch (SQLException e) {
            throw failure("insert", new SqlAndParams(sql), e);
        }
    }

    @Override
    public <T> T insertIgnore(T entity) {
        EntityMeta<T> meta = metaOf(entity);
        assignId(meta, entity);
        requireInitialVersion(meta, entity);
        InsertPlan plan = SqlGenerator.insertIgnore(meta, dialect);
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bindColumns(statement, plan.columns(), entity);
            statement.executeUpdate();
            return entity;
        } catch (SQLException e) {
            throw failure("insertIgnore", new SqlAndParams(plan.sql()), e);
        }
    }

    @Override
    public <T> int updateById(T entity) {
        EntityMeta<T> meta = metaOf(entity);
        Object id = requireId(meta, entity);
        UpdatePlan plan = SqlGenerator.updateById(meta, dialect);
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            int index = bindColumns(statement, plan.columns(), entity);
            index = bind(meta.idColumn(), statement, index, id);
            Object boundVersion = null;
            if (plan.isVersioned()) {
                boundVersion = resolveVersion(meta, plan.versionColumn(), entity);
                bind(plan.versionColumn(), statement, index, boundVersion);
            }
            int affected = statement.executeUpdate();
            if (affected == 1) {
                scheduleVersionBump(meta, plan.versionColumn(), entity, boundVersion);
            }
            return affected;
        } catch (SQLException e) {
            throw failure("updateById", new SqlAndParams(plan.sql()), e);
        }
    }

    @Override
    public <T> int updateSelective(T entity) {
        EntityMeta<T> meta = metaOf(entity);
        Object id = requireId(meta, entity);
        List<ColumnMeta> columns = meta.updatableColumns().stream()
                .filter(column -> column.read(entity) != null)
                .toList();
        if (columns.isEmpty()) {
            return 0;
        }
        UpdatePlan plan = SqlGenerator.update(meta, columns, dialect);
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            int index = bindColumns(statement, plan.columns(), entity);
            index = bind(meta.idColumn(), statement, index, id);
            Object boundVersion = null;
            if (plan.isVersioned()) {
                boundVersion = resolveVersion(meta, plan.versionColumn(), entity);
                bind(plan.versionColumn(), statement, index, boundVersion);
            }
            int affected = statement.executeUpdate();
            if (affected == 1) {
                scheduleVersionBump(meta, plan.versionColumn(), entity, boundVersion);
            }
            return affected;
        } catch (SQLException e) {
            throw failure("updateSelective", new SqlAndParams(plan.sql()), e);
        }
    }

    /**
     * Resolves the version value used to guard an update. Inside a transaction that already
     * bumped this instance, the pending value supersedes the stale field so saving the same
     * instance twice keeps working. A {@code null} wrapper version fails fast instead of silently
     * rendering {@code AND version = NULL}, which never matches and would look like a lock conflict.
     *
     * @param meta          the entity metadata
     * @param versionColumn the version column, never {@code null} here
     * @param entity        the entity being updated
     * @return the current version value, never {@code null}
     */
    private Object resolveVersion(EntityMeta<?> meta, ColumnMeta versionColumn, Object entity) {
        PendingVersionBump pending = pendingVersionBumps.get(entity);
        Object value = pending != null ? pending.value() : versionColumn.read(entity);
        if (value == null) {
            throw nullVersion(meta, versionColumn, "insert or update");
        }
        return value;
    }

    /**
     * Computes the next version and either writes it now (auto commit, so the statement is already
     * durable) or defers it until the surrounding transaction commits. A rollback therefore never
     * leaves the in-memory entity ahead of the stored row.
     *
     * @param meta          the entity metadata
     * @param versionColumn the version column, may be {@code null} for a non versioned entity
     * @param entity        the updated entity
     * @param current       the version value that guarded the update
     * @throws SQLException when the auto commit flag cannot be read
     */
    private void scheduleVersionBump(EntityMeta<?> meta, ColumnMeta versionColumn, Object entity, Object current)
            throws SQLException {
        if (versionColumn == null) {
            return;
        }
        Object next = nextVersion(meta, versionColumn, current);
        if (connection.getAutoCommit()) {
            versionColumn.write(entity, next);
        } else {
            pendingVersionBumps.put(entity, new PendingVersionBump(versionColumn, next));
        }
    }

    private static Object nextVersion(EntityMeta<?> meta, ColumnMeta versionColumn, Object current) {
        long currentValue = ((Number) current).longValue();
        long next = currentValue + 1L;
        Class<?> type = versionColumn.javaType();
        if (type == int.class || type == Integer.class) {
            if (next > Integer.MAX_VALUE) {
                throw versionOverflow(meta, versionColumn, currentValue);
            }
            return (int) next;
        }
        // A wrapped value would turn negative, which only happens at Long.MAX_VALUE
        if (next < currentValue) {
            throw versionOverflow(meta, versionColumn, currentValue);
        }
        return next;
    }

    private static OrmException versionOverflow(EntityMeta<?> meta, ColumnMeta versionColumn, long currentValue) {
        return new OrmException("Version of entity " + meta.type().getName() + " field '"
                + versionColumn.property() + "' overflowed while incrementing " + currentValue);
    }

    private static OrmException nullVersion(EntityMeta<?> meta, ColumnMeta versionColumn, String action) {
        return new OrmException("Entity " + meta.type().getName() + " has a null @Version field '"
                + versionColumn.property() + "'; set an initial version (for example 0 or 1) before " + action);
    }

    /**
     * Rejects a versioned entity without an initial version, so the insert never writes {@code NULL}
     * into the version column and every later update can match on a real value.
     */
    private static void requireInitialVersion(EntityMeta<?> meta, Object entity) {
        ColumnMeta versionColumn = meta.versionColumn();
        if (versionColumn != null && versionColumn.isInsertable() && versionColumn.read(entity) == null) {
            throw nullVersion(meta, versionColumn, "inserting");
        }
    }

    /**
     * Writes the version bumps deferred during a committed transaction into the in-memory entities.
     */
    private void applyPendingVersionBumps() {
        for (Map.Entry<Object, PendingVersionBump> entry : pendingVersionBumps.entrySet()) {
            PendingVersionBump bump = entry.getValue();
            bump.column().write(entry.getKey(), bump.value());
        }
        pendingVersionBumps.clear();
    }

    /**
     * A version bump waiting for the surrounding transaction to commit.
     *
     * @param column the version column
     * @param value  the version value to write on commit
     */
    private record PendingVersionBump(ColumnMeta column, Object value) {
    }

    @Override
    public <T> int deleteById(Class<T> type, Object id) {
        EntityMeta<T> meta = metaRegistry.require(type);
        SqlAndParams sql = SqlGenerator.deleteById(meta, id, dialect);
        try (PreparedStatement statement = connection.prepareStatement(sql.sql())) {
            bind(meta.idColumn(), statement, 1, id);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw failure("deleteById", sql, e);
        }
    }

    @Override
    public <T> int delete(Class<T> type, Condition<T> condition) {
        EntityMeta<T> meta = metaRegistry.require(type);
        SqlAndParams sql = SqlGenerator.delete(meta, condition, dialect);
        try (PreparedStatement statement = connection.prepareStatement(sql.sql())) {
            bindParams(statement, sql.params());
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw failure("delete", sql, e);
        }
    }

    @Override
    public <T> int batchInsert(List<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return 0;
        }
        EntityMeta<T> meta = metaOf(entities.getFirst());
        for (T entity : entities) {
            if (!meta.type().isInstance(entity)) {
                throw new OrmException("batchInsert requires entities of a single type, found "
                        + entity.getClass().getName() + " next to " + meta.type().getName());
            }
            assignId(meta, entity);
            requireInitialVersion(meta, entity);
        }
        InsertPlan plan = SqlGenerator.insert(meta, dialect);
        int chunkSize = chunkSize(plan.columns().size());
        try {
            boolean ownTransaction = connection.getAutoCommit();
            if (ownTransaction) {
                // Without a transaction every batched statement commits on its own, which is
                // orders of magnitude slower on databases that fsync per commit (SQLite)
                connection.setAutoCommit(false);
            }
            try {
                int affected = executeBatches(plan, chunkSize, entities);
                if (ownTransaction) {
                    connection.commit();
                }
                return affected;
            } catch (SQLException | RuntimeException e) {
                // Restoring auto commit implicitly commits, so a failure raised while binding
                // (a converter, for example) has to roll back before the finally block runs
                if (ownTransaction) {
                    rollbackQuietly(e);
                }
                throw e;
            } finally {
                if (ownTransaction) {
                    restoreAutoCommit();
                }
            }
        } catch (SQLException e) {
            throw failure("batchInsert", new SqlAndParams(plan.sql()), e);
        }
    }

    private <T> int executeBatches(InsertPlan plan, int chunkSize, List<T> entities) throws SQLException {
        int affected = 0;
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            int pending = 0;
            for (T entity : entities) {
                bindColumns(statement, plan.columns(), entity);
                statement.addBatch();
                pending++;
                if (pending == chunkSize) {
                    affected += countAffectedRows(statement.executeBatch());
                    pending = 0;
                }
            }
            if (pending > 0) {
                affected += countAffectedRows(statement.executeBatch());
            }
        }
        return affected;
    }

    private void rollbackQuietly(Throwable cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private void restoreAutoCommit() {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException e) {
            logger.warn("Failed to restore auto commit after a batch insert: {}", e.getMessage());
        }
    }

    @Override
    public int execute(@Language("SQL") String sql, Object... params) {
        requireSql(sql);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            statement.execute();
            return Math.max(statement.getUpdateCount(), 0);
        } catch (SQLException e) {
            throw failure("execute", new SqlAndParams(sql, params), e);
        }
    }

    @Override
    public <T> List<T> query(@Language("SQL") String sql, RowMapper<T> rowMapper, Object... params) {
        requireSql(sql);
        if (rowMapper == null) {
            throw new IllegalArgumentException("Row mapper must not be null");
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (resultSet.next()) {
                    rows.add(rowMapper.map(resultSet));
                }
                return rows;
            }
        } catch (SQLException e) {
            throw failure("query", new SqlAndParams(sql, params), e);
        }
    }

    @Override
    public List<Map<String, Object>> queryForList(@Language("SQL") String sql, Object... params) {
        return query(sql, DefaultSqlSession::mapRow, params);
    }

    private static Map<String, Object> mapRow(ResultSet resultSet) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        int columnCount = metaData.getColumnCount();
        Map<String, Object> row = new LinkedHashMap<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
            row.put(metaData.getColumnLabel(i), resultSet.getObject(i));
        }
        return row;
    }

    private static void requireSql(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("SQL must not be blank");
        }
    }

    @Override
    public <T> T upsert(T entity) {
        EntityMeta<T> meta = metaOf(entity);
        assignId(meta, entity);
        InsertPlan plan = SqlGenerator.upsert(meta, dialect);
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bindColumns(statement, plan.columns(), entity);
            statement.executeUpdate();
            return entity;
        } catch (SQLException e) {
            throw failure("upsert", new SqlAndParams(plan.sql()), e);
        }
    }

    @Override
    public void commit() {
        ensureOpen();
        try {
            if (connection.getAutoCommit()) {
                throw new OrmException("The session runs in auto commit mode, commit is managed by"
                        + " TransactionTemplate");
            }
            connection.commit();
            transactionCompleted = true;
            applyPendingVersionBumps();
        } catch (SQLException e) {
            throw new OrmException("Failed to commit the transaction", e);
        }
    }

    @Override
    public void rollback() {
        ensureOpen();
        try {
            if (connection.getAutoCommit()) {
                throw new OrmException("The session runs in auto commit mode, rollback is managed by"
                        + " TransactionTemplate");
            }
            connection.rollback();
            transactionCompleted = true;
            pendingVersionBumps.clear();
        } catch (SQLException e) {
            throw new OrmException("Failed to roll back the transaction", e);
        }
    }

    @Override
    public Connection connection() {
        return connection;
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        // A version bump only reaches the entity on commit; an uncommitted session discards it
        pendingVersionBumps.clear();
        try {
            if (!connection.getAutoCommit() && !transactionCompleted && !connection.isClosed()) {
                connection.rollback();
            }
        } catch (SQLException e) {
            logger.warn("Failed to roll back an uncommitted transaction before closing: {}", e.getMessage());
        }
        try {
            if (!connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            logger.error("Failed to close the database connection", e);
        }
    }

    private <T> EntityMeta<T> metaOf(T entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Entity must not be null");
        }
        @SuppressWarnings("unchecked")
        EntityMeta<T> meta = (EntityMeta<T>) metaRegistry.require(entity.getClass());
        return meta;
    }

    private <T> Object requireId(EntityMeta<T> meta, T entity) {
        Object id = meta.idValue(entity);
        if (id == null) {
            throw new OrmException("Entity " + meta.type().getName()
                    + " has no primary key value, set it before updating");
        }
        return id;
    }

    private <T> void assignId(EntityMeta<T> meta, T entity) {
        if (meta.idColumn().isDatabaseGenerated() || meta.idValue(entity) != null) {
            return;
        }
        switch (meta.idStrategy()) {
            case UUID -> meta.setId(entity, uuidIdGenerator.nextId());
            case ASSIGN_ID -> meta.setId(entity, assignIdGenerator.nextId());
            case INPUT -> throw new OrmException("Entity " + meta.type().getName()
                    + " requires a primary key value before insert (IdStrategy.INPUT)");
            default -> {
                // AUTO ids are produced by the database
            }
        }
    }

    private void readGeneratedKey(EntityMeta<?> meta, Object entity, PreparedStatement statement)
            throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            if (keys != null && keys.next()) {
                Object key = meta.idColumn().typeHandler().read(keys, 1);
                if (key != null) {
                    meta.idColumn().write(entity, key);
                }
            }
        }
    }

    private void readReturnedKey(EntityMeta<?> meta, Object entity, PreparedStatement statement)
            throws SQLException {
        try (ResultSet keys = statement.executeQuery()) {
            if (keys.next()) {
                Object key = meta.idColumn().typeHandler().read(keys, 1);
                if (key != null) {
                    meta.idColumn().write(entity, key);
                }
            }
        }
    }

    private <T> List<T> mapAll(EntityMeta<T> meta, ResultSet resultSet) throws SQLException {
        EntityRowMapper<T> mapper = new EntityRowMapper<>(meta);
        List<T> entities = new ArrayList<>();
        int[] indexes = null;
        while (resultSet.next()) {
            if (indexes == null) {
                indexes = mapper.resolveIndexes(resultSet);
            }
            entities.add(mapper.map(resultSet, indexes));
        }
        return entities;
    }

    private int bindColumns(PreparedStatement statement, List<ColumnMeta> columns, Object entity)
            throws SQLException {
        int index = 1;
        for (ColumnMeta column : columns) {
            bind(column, statement, index++, column.read(entity));
        }
        return index;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private int bind(ColumnMeta column, PreparedStatement statement, int index, Object value)
            throws SQLException {
        ((TypeHandler) column.typeHandler()).write(statement, index, value, dialect);
        return index + 1;
    }

    private void bindParams(PreparedStatement statement, Object[] params) throws SQLException {
        if (params == null) {
            return;
        }
        for (int i = 0; i < params.length; i++) {
            statement.setObject(i + 1, params[i]);
        }
    }

    private int chunkSize(int columnCount) {
        if (columnCount <= 0) {
            return 1;
        }
        int byParameterLimit = Math.max(1, dialect.maxParameters() / columnCount);
        return Math.max(1, Math.min(batchSize, byParameterLimit));
    }

    /**
     * Counts the rows a batch updated. JDBC reports {@link Statement#SUCCESS_NO_INFO} when the
     * driver cannot tell how many rows changed, which happens on MySQL with
     * {@code rewriteBatchedStatements=true}; every batch entry is exactly one insert, so such an
     * entry counts as one row instead of poisoning the sum with {@code -2}.
     */
    private static int countAffectedRows(int[] results) {
        int affected = 0;
        for (int result : results) {
            if (result > 0) {
                affected += result;
            } else if (result == Statement.SUCCESS_NO_INFO) {
                affected++;
            }
        }
        return affected;
    }

    private void ensureOpen() {
        if (closed) {
            throw new OrmException("The session is already closed");
        }
    }

    private OrmException failure(String operation, SqlAndParams sql, SQLException cause) {
        logger.error("ORM {} failed, SQL: {}, parameters: {} (values omitted, they may hold player data)",
                operation, sql.sql(), sql.params().length);
        logger.error(cause);
        return new OrmException("Failed to execute " + operation + ": " + cause.getMessage(), cause);
    }
}
