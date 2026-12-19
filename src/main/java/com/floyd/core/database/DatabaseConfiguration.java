package com.floyd.core.database;

import com.floyd.core.FloydPlugin;
import com.floyd.core.database.orm.OrmOptions;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.dialect.SqlDialects;
import com.floyd.core.database.orm.id.IdGenerator;
import com.floyd.core.database.orm.id.SnowflakeIdGenerator;
import com.floyd.core.database.orm.id.UuidIdGenerator;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.meta.SnakeCaseNamingStrategy;
import com.floyd.core.database.orm.session.SqlSessionFactory;
import com.floyd.core.database.orm.session.TransactionTemplate;
import com.floyd.core.database.orm.type.TypeHandlerRegistry;
import com.floyd.core.logging.ConsoleLoggerFactory;
import com.floyd.core.logging.Logger;
import com.floyd.core.settings.PluginSettingsManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates the database stack of a plugin annotated with {@link EnableDatabase}.
 * <p>
 * The class is registered by {@code FloydPlugin} only when the plugin class carries
 * {@link EnableDatabase}, so nothing here is created for a plugin that does not use a database: no
 * connection pool, no ORM beans, and no {@code database.*} keys in the config file.
 * <p>
 * It deliberately is <b>not</b> annotated with {@code @Configuration}: it lives under
 * {@code com.floyd.core}, which every plugin component scans, so a stereotype would activate it
 * even for plugins that did not opt in. It is registered as a lite configuration instead.
 * <p>
 * Bean names are stable so a plugin can override any of them by declaring a bean with the same
 * name: {@code databaseManager}, {@code floydTypeHandlerRegistry}, {@code floydEntityMetaRegistry},
 * {@code floydSqlDialect}, {@code sqlSessionFactory}, {@code transactionTemplate}.
 *
 * @author floyd
 */
public class DatabaseConfiguration {

    private static final Logger logger = ConsoleLoggerFactory.get(DatabaseConfiguration.class);

    /**
     * Exposes the framework {@code database.*} settings. It is a bean only here, so a plugin
     * without {@link EnableDatabase} never grows those keys in its config file.
     *
     * @return the database settings holder
     */
    @Bean
    public DatabaseSettings databaseSettings() {
        return new DatabaseSettings();
    }

    /**
     * Builds the connection pool from the {@code database.*} configuration. SQLite is forced to a
     * single connection so the file never suffers write contention.
     *
     * @param settings the plugin settings manager
     * @return the database manager, closed when the context shuts down
     */
    @Bean(destroyMethod = "close")
    public DatabaseManager databaseManager(PluginSettingsManager settings) {
        DatabaseType type = parseType(settings.getProperty(DatabaseSettings.TYPE));
        int poolSize = settings.getProperty(DatabaseSettings.POOL_SIZE);
        if (type == DatabaseType.SQLITE && poolSize != 1) {
            logger.info("SQLite uses a single writer, connection pool size forced from {} to 1", poolSize);
            poolSize = 1;
        }
        DatabaseManager manager = new DatabaseManager(
                FloydPlugin.instance(),
                type.name(),
                settings.getProperty(DatabaseSettings.HOST),
                settings.getProperty(DatabaseSettings.PORT),
                settings.getProperty(DatabaseSettings.NAME),
                settings.getProperty(DatabaseSettings.USER),
                settings.getProperty(DatabaseSettings.PASSWORD),
                poolSize,
                parseProperties(settings.getProperty(DatabaseSettings.JDBC_PROPERTIES)));
        logger.info("Database initialized: type={}, url={}, poolSize={}", type, manager.jdbcUrl(), poolSize);
        return manager;
    }

    /**
     * Type handler registry shared by the metadata registry and the sessions.
     *
     * @return a new registry with the built-in handlers
     */
    @Bean
    public TypeHandlerRegistry floydTypeHandlerRegistry() {
        return new TypeHandlerRegistry();
    }

    /**
     * Entity metadata registry, cached per class.
     *
     * @param typeHandlerRegistry the shared type handler registry
     * @return the metadata registry
     */
    @Bean
    public EntityMetaRegistry floydEntityMetaRegistry(TypeHandlerRegistry typeHandlerRegistry) {
        return new EntityMetaRegistry(typeHandlerRegistry, new SnakeCaseNamingStrategy());
    }

    /**
     * SQL dialect derived from the connection provider type.
     *
     * @param connectionProvider the connection provider
     * @return the matching dialect
     */
    @Bean
    public SqlDialect floydSqlDialect(ConnectionProvider connectionProvider) {
        return SqlDialects.of(connectionProvider.getType());
    }

    /**
     * ORM session factory. An optional {@link OrmOptions} bean customises the id generator, the
     * snowflake node and the batch size; without it {@link OrmOptions#defaults()} is used.
     *
     * @param connectionProvider   the connection provider
     * @param entityMetaRegistry   the metadata registry
     * @param optionsProvider      optional tuning
     * @return the session factory
     */
    @Bean
    public SqlSessionFactory sqlSessionFactory(ConnectionProvider connectionProvider,
                                               EntityMetaRegistry entityMetaRegistry,
                                               ObjectProvider<OrmOptions> optionsProvider) {
        OrmOptions options = optionsProvider.getIfAvailable(OrmOptions::defaults);
        IdGenerator<Long> idGenerator = options.idGenerator() != null
                ? options.idGenerator()
                : new SnowflakeIdGenerator(options.workerId(), options.datacenterId());
        return new SqlSessionFactory(connectionProvider, entityMetaRegistry, new UuidIdGenerator(),
                idGenerator, options.batchSize());
    }

    /**
     * Transaction template of the session factory.
     *
     * @param sessionFactory the session factory
     * @return the shared transaction template
     */
    @Bean
    public TransactionTemplate transactionTemplate(SqlSessionFactory sessionFactory) {
        return sessionFactory.transactionTemplate();
    }

    private static DatabaseType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return DatabaseType.SQLITE;
        }
        try {
            return DatabaseType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported database type '" + raw
                    + "', expected SQLITE, MYSQL or PGSQL", e);
        }
    }

    /**
     * Parses {@code a=b&c=d} into an ordered map, ignoring blank segments and blank keys.
     *
     * @param raw raw value, may be null or blank
     * @return ordered parameters
     */
    static Map<String, String> parseProperties(String raw) {
        Map<String, String> properties = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return properties;
        }
        for (String segment : raw.split("&")) {
            String trimmed = segment.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int idx = trimmed.indexOf('=');
            if (idx <= 0) {
                continue;
            }
            properties.put(trimmed.substring(0, idx).trim(), trimmed.substring(idx + 1).trim());
        }
        return properties;
    }
}
