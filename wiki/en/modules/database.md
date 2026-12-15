# Database

The database module has two parts: `DatabaseManager` (a HikariCP pool) and a set of lightweight SQL builders (`Create` / `Select` / `Insert` / `Update` / `Delete` / `Show` / `Alter`).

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

## Field Types

Builders describe columns with `Field` objects rather than raw strings. Each field exposes two type names:

- `getSqlTypeStr()`: the DDL type for the current dialect
- `getUnifyTypeStr()`: a dialect-neutral name (`STRING` / `INTEGER` / `LONG` / `FLOAT` / `BOOLEAN` / `TIMESTAMP`) used by CSV backup

| Field class | Java type | Unified type |
| --- | --- | --- |
| `FieldString` | `String` | `STRING` |
| `FieldInteger` | `Integer` | `INTEGER` |
| `FieldLong` | `Long` | `LONG` |
| `FieldFloat` | `Float` | `FLOAT` |
| `FieldBoolean` | `Boolean` | `BOOLEAN` |
| `FieldTimestamp` | `java.sql.Timestamp` | `TIMESTAMP` |

A field is either a column definition (name only) or a value carrier (name + value):

```java
// Column definition: DDL, queries
FieldLong id = new FieldLong("id");

// Value carrier: INSERT / UPDATE
FieldString name = new FieldString("name", "Steve");
```

## Creating Tables

```java
Create.create()
        .table("player_backpack")
        .column(Column.of(new FieldLong("id")).primary().serial())
        .column(Column.of(new FieldString("player_uuid")).notNull().unique())
        .column(Column.of(new FieldInteger("level")).notNull().defaultSqlVal("1"))
        .column(Column.of(new FieldLong("backpack_id"))
                .foreign("backpack", new FieldLong("id")))
        .execute();
```

`Column` modifiers:

| Method | Generated fragment |
| --- | --- |
| `primary()` | `PRIMARY KEY` |
| `serial()` | `AUTOINCREMENT` (SQLite) / `AUTO_INCREMENT` (MySQL) / `SERIAL` (PG) |
| `notNull()` | `NOT NULL` |
| `unique()` | `UNIQUE` |
| `unique(Field<?>...)` | Composite key `UNIQUE (a, b)` |
| `defaultSqlVal("1")` | `DEFAULT 1` (raw SQL — mind injection) |
| `foreign(table, column)` | `REFERENCES table(col) ON DELETE CASCADE` |

`CREATE TABLE` always includes `IF NOT EXISTS`, so it is safe to repeat.

`Create.create()` / `Column.of(field)` resolve the dialect from `DatabaseManager.instance`. Outside a Bukkit runtime (CLI tools, tests, demos) use the explicit-dialect overloads and own the connection yourself:

```java
Create backpack = Create.create(DatabaseType.SQLITE).table("player_backpack");
backpack.column(new FieldInteger("id")).primary().serial();   // column(Field) renders for this statement's dialect
backpack.column(new FieldString("player_uuid")).notNull();

try (Connection connection = provider.getConnection()) {
    backpack.execute(connection);   // runs the DDL, the caller keeps ownership of the connection
}
System.out.println(backpack.getSql());
```

`Create.create(DatabaseType)`, `Column.of(Field, DatabaseType)` and `Field#getSqlTypeStr(DatabaseType)` for the built-in fields never read the singleton, so they work without `DatabaseManager`. The default implementation of `Field#getSqlTypeStr(DatabaseType)` falls back to `getSqlTypeStr()`, which a custom `Field` subclass usually implements by reading `DatabaseManager.instance`, so **a custom field must override that overload** or the explicit-dialect path still throws a `NullPointerException`.

## Querying

```java
List<Map<String, Field<?>>> rows = Select
        .select(new FieldLong("id"), new FieldString("player_uuid"), new FieldInteger("level"))
        .from("player_backpack")
        .where("player_uuid = ?", uuid)
        .ascend("id")
        .execute();

for (Map<String, Field<?>> row : rows) {
    long id = (Long) row.get("id").getValue();
    String owner = (String) row.get("player_uuid").getValue();
}
```

| Method | Description |
| --- | --- |
| `select(Field<?>...)` | Columns to read; without arguments it emits `SELECT *`, but result parsing needs column definitions — pass them explicitly |
| `from(String)` | Table name |
| `where(String, Object...)` | Condition plus bound parameters (`?` handled by `PreparedStatement`) |
| `where(String)` | Condition without parameters |
| `ascend(String)` / `descend(String)` | Ordering, combinable |
| `execute()` | Returns `List<Map<String, Field<?>>>` keyed by column name |

::: warning Results are parsed by the given column definitions
`execute()` uses the `Field` instances you pass to decide how to read each column (`getString` / `getInt` / ...). Columns that do not exist cause a `SQLException`.
:::

## Inserting

```java
Map<String, Field<?>> inserted = Insert.insert()
        .into("player_backpack")
        .values(new FieldString("player_uuid", uuid),
                new FieldInteger("level", 1))
        .returning(new FieldLong("id"))
        .execute();

long newId = (Long) inserted.get("id").getValue();
```

| Method | Description |
| --- | --- |
| `values(Field<?>...)` | Column names plus values (from `Field#getValue()`) |
| `returning(Field<?>...)` | Columns to return |
| `onConflict(String...)` | Conflict target columns |
| `doNothing()` | Ignore conflicts (PG/SQLite `ON CONFLICT DO NOTHING`, MySQL `INSERT IGNORE`) |
| `doUpdate()` | Update on conflict (PG/SQLite `ON CONFLICT ... DO UPDATE SET`, MySQL `ON DUPLICATE KEY UPDATE`) |

Dialect handling is internal:

- PG / SQLite use `RETURNING` in a single round trip;
- MySQL has no `RETURNING`, so it uses `LAST_INSERT_ID()` and re-queries with `id = ?`.

::: warning MySQL requires an `id` primary key
The MySQL path hardcodes `where("id = ?", id)`, so `returning(...)` on MySQL assumes the primary key column is named `id`.
:::

## Updating and Deleting

```java
int affected = Update.update("player_backpack")
        .set(new FieldInteger("level", 5))
        .where("player_uuid = ?", uuid)
        .execute();

int deleted = Delete.delete()
        .from("player_backpack")
        .where("level < ?", 1)
        .execute();
```

Both return the affected row count. `Update` binds `SET` values first, then `WHERE` values.

## Schema Inspection and Changes

```java
// Table list
List<String> tables = Show.show().tables().execute();

// Column info: name → field definition (type mapped back from the dialect)
Map<String, Field<?>> columns = Show.show().columns().from("player_backpack").execute();

// Add / drop a column (idempotent)
Alter.alter().table("player_backpack")
        .add().column(Column.of(new FieldTimestamp("updated_at"))).execute();

Alter.alter().table("player_backpack")
        .drop().column(new FieldTimestamp("updated_at")).execute();
```

`Add` / `Drop` inspect the current columns first, so they are safe to call during startup as a lightweight migration.

## CSV Backup

```java
// Export: header row of column names, second row of unified types, then data
Backup.exportCsv("player_backpack", new File(dataDir, "backpack.csv"), "id");

// Import: rebuilds fields from the type row, skipping conflicts (onConflict + doNothing)
Backup.importCsv("player_backpack", new File(dataDir, "backpack.csv"), "id");
```

Export uses `getUnifyTypeStr()`, so CSV files can move across databases (PG → SQLite, etc.).

## Caveats

| Topic | Detail |
| --- | --- |
| Transactions | Each builder acquires its own auto-commit connection; the **builders alone do not span statements**. Use the ORM's `TransactionTemplate` below (or manage a connection and `setAutoCommit(false)` yourself) |
| SQL injection | `where` parameters are bound; `defaultSqlVal`, table and column names are concatenated — never pass external input |
| Leaks | Builders use try-with-resources, but `Select#execute` does not close the `ResultSet` explicitly (it closes with the connection) |
| Threading | All JDBC calls are **blocking**. Large queries on the main thread will lag the server — use an async scheduler |
| Dialect | Every builder reads `DatabaseManager.instance.getType()` on entry; an uninitialized instance throws NPE |

## ORM mapping and CRUD

> The SQL builders above commit each statement on its own and do not span statements. Use the ORM below when you need PO ↔ table mapping, lambda conditions or transactions.

`com.floyd.core.database.orm` is a lightweight ORM on top of the SQL builders. The entry point is `SqlSessionFactory` (`@EnableDatabase` wires one for you):

```java
SqlSessionFactory factory = new SqlSessionFactory(databaseManager);
TransactionTemplate transactions = factory.transactionTemplate();

// Auto commit: every statement commits on its own
try (SqlSession session = factory.openSession()) {
    session.insert(entity);
}

// Transaction: one connection, committed on success, rolled back on a throwable
transactions.run(session -> {
    session.insert(first);
    session.updateById(first);
});
```

A `SqlSession` is not thread safe and must be closed; prefer going through `TransactionTemplate`. The `SqlSessionFactory(provider, workerId, datacenterId)` overload chooses the snowflake node; the batch size defaults to 500 and can be overridden with the five argument constructor or `OrmOptions`.

### Entity mapping

```java
@Table("player_backpack")               // required, schema.table is allowed
public class PlayerBackpack {
    @Id(strategy = IdStrategy.INPUT)    // required, exactly one
    private String playerUuid;
    @Column("display_name")             // optional: when the column differs by convention
    private String name;
    @Column(ignore = true)              // a derived field that is not persisted
    private int cachedTotal;
    @Enumerated(EnumType.ORDINAL)       // enum storage, NAME by default
    private Switch state;
    private Instant createdAt;          // built-in type handler
}
```

- Fields without `@Column` map through `SnakeCaseNamingStrategy` (`createdAt` → `created_at`).
- `static` / `transient` / `@Column(ignore = true)` fields are skipped; a database generated key is never part of `INSERT`.
- The class must be concrete; a missing `@Table`/`@Id`, a duplicate column, or more than one `@Id`/`@Version` throws `EntityMappingException` when the metadata is first built.
- `@Column(insertable = false)` / `updatable = false` keep a column out of `INSERT` / `UPDATE`.
- `@Convert(MyConverter.class)` uses a `ValueConverter` to store arbitrary types (for example `List<ItemStack>` as JSON); the converter needs a public no-arg constructor.

### Primary key strategies (`IdStrategy`)

| Strategy | Detail |
| --- | --- |
| `AUTO` | Database generated; a `Long` / `Integer` field, read back after the insert |
| `INPUT` | Assigned by the caller, nothing generated |
| `UUID` | A random `UUID` is assigned when the field is `null` |
| `SNOWFLAKE` | A snowflake `Long` is assigned when the field is `null`; processes sharing a database need distinct worker/datacenter ids |

An `AUTO` entity cannot use `upsert` (it needs an assigned key).

### Built-in field types

`TypeHandlerRegistry` registers `String`, `Integer`, `Long`, `Double`, `Float`, `Boolean`, `BigDecimal`, `UUID`, `byte[]`, `Instant`, `LocalDateTime`, `LocalDate`, `java.util.Date` and enums (`@Enumerated`). Primitives are boxed automatically; use `@Convert` or register a custom `TypeHandler` for anything else.

`java.util.Date` is mapped as a JDBC `TIMESTAMP` (millisecond precision): writes and condition parameters are converted to `java.sql.Timestamp`, and reads accept the `Timestamp` / `java.sql.Date` / `LocalDateTime` / `Instant` / numeric / string shapes drivers return. The support is meant for legacy entities; prefer `Instant` / `LocalDateTime` / `LocalDate` in new entities.

### CRUD (`SqlSession`)

| Method | Detail |
| --- | --- |
| `selectById(type, id)` | By primary key, `null` when absent |
| `selectOne(type, condition)` | At most one row; more than one throws `OrmException` |
| `selectList(type, condition[, sort])` | Multiple rows |
| `count(type, condition)` | Row count |
| `insert(entity)` | Insert, fills the generated key |
| `insertIgnore(entity)` | Skip a uniqueness conflict, other violations still fail |
| `upsert(entity)` | Insert or update by primary key; rejected for a `@Version` entity |
| `updateById(entity)` | Updates every updatable column |
| `updateSelective(entity)` | Updates only non-`null` fields (wrapper types; primitives always write) |
| `deleteById(type, id)` / `delete(type, condition)` | Delete; an empty `delete` condition is rejected |
| `batchInsert(list)` | Batched single statement, one transaction, any failure rolls back |

### Conditions and sorting

Conditions name columns through method references and bind parameters through the type handlers, so there is no hand written column name and no injection:

```java
Condition<PlayerBackpack> condition = Condition.where(PlayerBackpack.class)
        .eq(PlayerBackpack::getOwner, uuid)
        .ge(PlayerBackpack::getLevel, 2)
        .or(Condition.where(PlayerBackpack.class).isNull(PlayerBackpack::getName));

List<PlayerBackpack> rows = session.selectList(PlayerBackpack.class, condition,
        Sort.desc(PlayerBackpack.class, PlayerBackpack::getLevel).thenAsc(PlayerBackpack::getId));
```

Supports `eq / ne / gt / ge / lt / le / like / isNull / isNotNull / between / in / notIn / and / or / raw`. Empty conditions and an empty `notIn` are rejected (the always true filter used to let a `DELETE` wipe the table). `Sort` supports `asc` / `desc` with `thenAsc` / `thenDesc`.

### Transactions

`TransactionTemplate.execute/run` binds one `SqlSession` and connection to the thread: commit on normal return, rollback on a throwable. A nested call reuses the outer transaction and only creates a savepoint, so a failing inner block rolls back to that savepoint. You can also call `session.commit()` / `rollback()` on a non auto commit session. The optimistic-lock version write-back reaches the entity only after the transaction commits.

## ORM optimistic locking (`@Version`)

`com.floyd.core.database.orm` maps PO to table (`SqlSession` / `TransactionTemplate`). Concurrent writes use `@Version`:

```java
@Table("player_backpack")
public class PlayerBackpack {
    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;
    @Version
    private long version;      // the caller writes 1 on the first row
}
```

Contract:

| Behavior | Detail |
| --- | --- |
| `updateById` / `updateSelective` | Renders `SET ..., version = version + 1 WHERE pk = ? AND version = ?`, using the entity's current version (or the pending one inside a transaction) as the expected value |
| Returns 1 | The write succeeded and the **in-memory version is incremented**: immediately in auto commit, or once the surrounding transaction commits (discarded on rollback, so the entity never runs ahead of the row). The same instance can be saved again |
| Returns 0 | The version was already changed by someone else, or the row is gone; no exception, the caller decides to reload or give up |
| `upsert` | Throws `OrmException` for a `@Version` entity: overwriting by primary key would bypass the lock, use `updateById` |
| `insert` / `batchInsert` / `delete` | Not covered by the lock; the caller supplies the version on insert (usually 1). `insert` / `insertIgnore` / `batchInsert` fail fast with `OrmException` when a wrapper version is `null` (a stored `NULL` would render `AND version = NULL`, which never matches) |
| Type | A `@Version` field must be `long` / `Long` / `int` / `Integer` and must not be the `@Id` field; an increment overflow (`int` past its max, `long` past `Long.MAX_VALUE`) throws `OrmException` |

::: warning Transactions and nested savepoints
The bump is deferred to the transaction outcome: written back on commit, discarded on rollback. If a nested `TransactionTemplate` block (savepoint) updates the same instance and then rolls that block back, the framework receives no savepoint-rollback notice and the in-memory version can end up ahead; reload the entity with `selectById` in that case.
:::

## Database auto-configuration (`@EnableDatabase`)

Annotate the plugin main class with `@EnableDatabase` and the framework creates the connection pool and wires the whole ORM; without it the database is never touched (no pool, ORM dormant), so a plugin that only uses the framework pays nothing.

```java
@EnableDatabase
public class MyPlugin extends FloydPlugin { ... }
```

`FloydPlugin` detects the annotation and registers `FloydDatabaseConfiguration`, which builds the `DatabaseManager` from the framework `database.*` settings and declares the whole ORM chain (`TypeHandlerRegistry`, `EntityMetaRegistry`, `SqlDialect`, `SqlSessionFactory`, `TransactionTemplate`) right there in the same class.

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

Tuning: define an `OrmOptions` bean (`workerId` / `datacenterId` / `batchSize`) to change the snowflake node and batch size; without it `OrmOptions.defaults()` (1/1/500) is used. Override any wired bean with a bean of the same name.

Implementation note: `FloydDatabaseConfiguration` is deliberately not annotated with `@Configuration` — it sits under `com.floyd.core`, which every plugin scans, so a stereotype would create a pool even for plugins that did not opt in; `FloydPlugin` registers it as a lite configuration when it sees `@EnableDatabase`. Because being registered already means the database is enabled, the ORM beans are plain `@Bean` methods of that class — no extra presence check and no `BeanDefinitionRegistryPostProcessor`. `DatabaseSettings` is likewise a bean declared there (not a `@Component`), so an opted-out plugin never generates the `database.*` keys.
