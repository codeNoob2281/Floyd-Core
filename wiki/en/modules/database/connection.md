# Connection and Configuration

`DatabaseManager` is the HikariCP connection pool (it implements `ConnectionProvider`). This page covers the supported databases, pool initialization and connection management, plus `@EnableDatabase` auto-configuration; see [SQL Builders](/en/modules/database/sql-builder) and [ORM Mapping and CRUD](/en/modules/database/orm) for the other two parts.

## Supported Databases

| Type | `DatabaseType` | JDBC URL |
| --- | --- | --- |
| PostgreSQL | `PGSQL` | `jdbc:postgresql://host:port/db` |
| MySQL | `MYSQL` | `jdbc:mysql://host:port/db` |
| SQLite | `SQLITE` | `jdbc:sqlite:<data folder>/<name>.db` (host/port ignored) |

SQLite files always live in the plugin data folder; the `name` argument is the file name without `.db`.

## Initialization

```java
@Configuration
public class DatabaseConfig {

    @Bean(destroyMethod = "close")
    public DatabaseManager databaseManager(PluginSettingsManager settings) {
        return new DatabaseManager(
                FloydPlugin.instance(),
                settings.getProperty(DbSettings.TYPE),      // PGSQL / MYSQL / SQLITE
                settings.getProperty(DbSettings.HOST),
                settings.getProperty(DbSettings.PORT),
                settings.getProperty(DbSettings.NAME),
                settings.getProperty(DbSettings.USER),
                settings.getProperty(DbSettings.PASSWORD));
    }
}
```

Fixed pool settings:

| Parameter | Value |
| --- | --- |
| `maximumPoolSize` | 10 |
| `minimumIdle` | 2 |
| `idleTimeout` | 60,000 ms |
| `connectionTimeout` | 30,000 ms |
| `maxLifetime` | 1,800,000 ms |

`type` is case-insensitive (uppercased internally); an unknown value throws `IllegalArgumentException: Unsupported database type`.

A `DatabaseManager` constructor also accepts `(int poolSize, Map<String, String> jdbcProperties)`. The properties are handed to the MySQL / PostgreSQL driver as connection properties, not appended to the URL, so values containing `&`, `=`, `,` or spaces need no percent encoding. For SQLite the caller properties are ignored, but the pool always receives `journal_mode=WAL`, `busy_timeout=5000` and `synchronous=NORMAL` as driver properties, so **every** new connection gets them, not only the first one. `DatabaseManager#buildJdbcUrl(type, host, port, name, dataFolder)` is a pure static helper for the URL alone.

::: warning Single instance
`DatabaseManager` stores its instance in the static field `instance`, and every builder reads the dialect from it. A plugin holds one connection configuration at a time; for multiple data sources manage a `DataSource` yourself and use plain JDBC.
:::

## Connection Management

```java
// Get a connection (the pool is created lazily)
try (Connection conn = DatabaseManager.instance.getConnection()) {
    // ...
}

// Rebuild the pool after a config change
DatabaseManager.instance.reconnect();

// Close
DatabaseManager.instance.close();
```

## Database auto-configuration (`@EnableDatabase`)

Annotate the plugin main class with `@EnableDatabase` and the framework creates the connection pool and wires the whole ORM; without it the database is never touched (no pool, ORM dormant), so a plugin that only uses the framework pays nothing.

```java
@EnableDatabase
public class MyPlugin extends FloydPlugin { ... }
```

`FloydPlugin` detects the annotation and registers `DatabaseConfiguration`, which builds the `DatabaseManager` from the framework `database.*` settings and declares the whole ORM chain (`TypeHandlerRegistry`, `EntityMetaRegistry`, `SqlDialect`, `SqlSessionFactory`, `TransactionTemplate`) right there in the same class.

`database.*` settings (provided by the framework `DatabaseSettings`, registered **only when `@EnableDatabase` is present**, so plugins that do not opt in never grow these keys):

| Key | Default | Meaning |
| --- | --- | --- |
| `database.type` | `SQLITE` | `SQLITE` / `MYSQL` / `PGSQL`, case insensitive |
| `database.host` / `port` / `name` / `user` / `password` | `127.0.0.1` / `3306` / `floyd` / `root` / empty | MySQL / PostgreSQL only; SQLite uses `name` as the file name |
| `database.jdbc-properties` | empty | Passed to the MySQL / PostgreSQL driver as connection properties (`key=value` joined by `&`, values need no URL encoding), ignored for SQLite. Add `allowPublicKeyRetrieval=true` on demand for MySQL 8 non SSL accounts; `useSSL` is deprecated, prefer `sslMode` |
| `database.pool-size` | `10` | Pool size; SQLite is forced to 1 |

Wired beans:

| Bean name | Type |
| --- | --- |
| `databaseManager` | `DatabaseManager` (also the `ConnectionProvider`) |
| `floydTypeHandlerRegistry` | `TypeHandlerRegistry` |
| `floydEntityMetaRegistry` | `EntityMetaRegistry` (snake case naming) |
| `floydSqlDialect` | `SqlDialect` (derived from `ConnectionProvider#getType()`) |
| `sqlSessionFactory` | `SqlSessionFactory` |
| `transactionTemplate` | `TransactionTemplate` (i.e. `sqlSessionFactory.transactionTemplate()`) |

The plugin only needs `@Autowired SqlSessionFactory` / `TransactionTemplate`; override any wired bean with a bean of the same name.

Tuning: define an `OrmOptions` bean (`workerId` / `datacenterId` / `batchSize` / `idGenerator`) to change the snowflake node, batch size and the global `ASSIGN_ID` id generator; without it `OrmOptions.defaults()` (1/1/500, built-in snowflake generator) is used. Override any wired bean with a bean of the same name.

Implementation note: `DatabaseConfiguration` is deliberately not annotated with `@Configuration` — it sits under `com.floyd.core`, which every plugin scans, so a stereotype would create a pool even for plugins that did not opt in; `FloydPlugin` registers it as a lite configuration when it sees `@EnableDatabase`. Because being registered already means the database is enabled, the ORM beans are plain `@Bean` methods of that class — no extra presence check and no `BeanDefinitionRegistryPostProcessor`. `DatabaseSettings` is likewise a bean declared there (not a `@Component`), so an opted-out plugin never generates the `database.*` keys.
