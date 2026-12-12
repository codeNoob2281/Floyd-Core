package com.floyd.core.database.orm.session;

import com.floyd.core.database.ConnectionProvider;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.dialect.SqlDialects;
import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.database.orm.id.IdGenerator;
import com.floyd.core.database.orm.id.SnowflakeIdGenerator;
import com.floyd.core.database.orm.id.UuidIdGenerator;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

/**
 * Entry point of the ORM: creates sessions and the transaction template.
 * <p>
 * Wiring with the existing connection pool only needs a {@link ConnectionProvider}:
 * <pre>
 *     SqlSessionFactory factory = new SqlSessionFactory(databaseManager);
 *     TransactionTemplate transactions = factory.transactionTemplate();
 * </pre>
 *
 * @author floyd
 */
public final class SqlSessionFactory {

    private static final int DEFAULT_BATCH_SIZE = 500;

    private final ConnectionProvider connectionProvider;
    private final SqlDialect dialect;
    private final EntityMetaRegistry metaRegistry;
    private final IdGenerator<UUID> uuidIdGenerator;
    private final IdGenerator<Long> snowflakeIdGenerator;
    private final int batchSize;
    private final TransactionTemplate transactionTemplate;

    /**
     * Creates a factory with the default metadata registry and id generators.
     * <p>
     * The snowflake generator uses the default node {@code (worker 1, datacenter 1)}, which is
     * only safe when a single instance writes to the database. Two instances, or two servers
     * sharing one database, must use {@link #SqlSessionFactory(ConnectionProvider, long, long)}
     * with distinct node ids, otherwise {@code IdStrategy.SNOWFLAKE} keys collide.
     *
     * @param connectionProvider the connection source, for example {@code DatabaseManager}
     */
    public SqlSessionFactory(ConnectionProvider connectionProvider) {
        this(connectionProvider, new EntityMetaRegistry(), new UuidIdGenerator(), new SnowflakeIdGenerator(),
                DEFAULT_BATCH_SIZE);
    }

    /**
     * Creates a factory with a configured snowflake node.
     * <p>
     * Every instance sharing a database must pass a distinct worker or datacenter id, otherwise
     * {@code IdStrategy.SNOWFLAKE} keys collide. The ids belong to the deployment, not to the
     * database, so they cannot be derived from the connection.
     *
     * @param connectionProvider the connection source
     * @param workerId           worker id, 0 to 31
     * @param datacenterId       datacenter id, 0 to 31
     */
    public SqlSessionFactory(ConnectionProvider connectionProvider, long workerId, long datacenterId) {
        this(connectionProvider, new EntityMetaRegistry(), new UuidIdGenerator(),
                new SnowflakeIdGenerator(workerId, datacenterId), DEFAULT_BATCH_SIZE);
    }

    /**
     * Creates a factory with custom collaborators, mainly useful for tests.
     *
     * @param connectionProvider    the connection source
     * @param metaRegistry          the entity metadata registry
     * @param uuidIdGenerator       generator for {@code IdStrategy.UUID}
     * @param snowflakeIdGenerator  generator for {@code IdStrategy.SNOWFLAKE}
     * @param batchSize             rows per batch chunk, clamped by the dialect parameter limit
     */
    public SqlSessionFactory(ConnectionProvider connectionProvider,
                             EntityMetaRegistry metaRegistry,
                             IdGenerator<UUID> uuidIdGenerator,
                             IdGenerator<Long> snowflakeIdGenerator,
                             int batchSize) {
        if (connectionProvider == null) {
            throw new IllegalArgumentException("Connection provider must not be null");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("Batch size must be positive");
        }
        this.connectionProvider = connectionProvider;
        this.dialect = SqlDialects.of(connectionProvider.getType());
        this.metaRegistry = metaRegistry;
        this.uuidIdGenerator = uuidIdGenerator;
        this.snowflakeIdGenerator = snowflakeIdGenerator;
        this.batchSize = batchSize;
        this.transactionTemplate = new TransactionTemplate(this);
    }

    /**
     * Opens a session in auto commit mode: every statement is committed immediately.
     *
     * @return a new session, the caller must close it
     */
    public SqlSession openSession() {
        return openSession(true);
    }

    /**
     * Opens a session.
     *
     * @param autoCommit whether statements commit immediately
     * @return a new session, the caller must close it
     */
    public SqlSession openSession(boolean autoCommit) {
        Connection connection;
        try {
            connection = connectionProvider.getConnection();
        } catch (SQLException e) {
            throw new OrmException("Failed to obtain a database connection", e);
        }
        try {
            connection.setAutoCommit(autoCommit);
        } catch (SQLException e) {
            closeQuietly(connection);
            throw new OrmException("Failed to configure the database connection", e);
        }
        return new DefaultSqlSession(connection, dialect, metaRegistry, uuidIdGenerator, snowflakeIdGenerator,
                batchSize);
    }

    private static void closeQuietly(Connection connection) {
        try {
            connection.close();
        } catch (SQLException ignored) {
            // Nothing else can be done, the original failure is more useful
        }
    }

    /**
     * Returns the transaction template of this factory. The template keeps one transaction per
     * thread, so the instance is shared and must not be recreated per call.
     *
     * @return the transaction template
     */
    public TransactionTemplate transactionTemplate() {
        return transactionTemplate;
    }

    /**
     * Returns the connection source.
     *
     * @return the connection provider
     */
    public ConnectionProvider connectionProvider() {
        return connectionProvider;
    }

    /**
     * Returns the dialect matching the connection provider.
     *
     * @return the dialect
     */
    public SqlDialect dialect() {
        return dialect;
    }

    /**
     * Returns the entity metadata registry.
     *
     * @return the registry
     */
    public EntityMetaRegistry metaRegistry() {
        return metaRegistry;
    }

    /**
     * Returns the configured batch size.
     *
     * @return the batch size
     */
    public int batchSize() {
        return batchSize;
    }
}
