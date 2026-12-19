# Changelog

## [Unreleased]

### Breaking Changes
- ORM: `IdStrategy.SNOWFLAKE` has been renamed to `IdStrategy.ASSIGN_ID`; replace `@Id(strategy = IdStrategy.SNOWFLAKE)` with `@Id(strategy = IdStrategy.ASSIGN_ID)`. The built-in snowflake generator remains the default, and `OrmOptions#idGenerator` can replace it globally
- Database: the auto-configuration class `FloydDatabaseConfiguration` has been renamed to `DatabaseConfiguration`; update imports and any manual bean registration. Plugins using `@EnableDatabase` need no change
- ORM: `OrmOptions` gained an `idGenerator` record component; use the 3-argument constructor `new OrmOptions(workerId, datacenterId, batchSize)` or the 4-argument constructor with a generator. Code that deconstructs the record with a 3-component pattern must be updated

### Features
- ORM: rename `IdStrategy.SNOWFLAKE` to `IdStrategy.ASSIGN_ID`; the built-in snowflake generator remains the default and a custom global `IdGenerator<Long>` can be supplied through `OrmOptions#idGenerator`
- ORM: `SqlSession` exposes raw SQL entry points — `execute(String, Object...)` runs DML / DDL and returns the affected row count, `query(String, RowMapper, Object...)` maps rows through a `RowMapper` and `queryForList(String, Object...)` returns column-label keyed maps; all share the session connection and transaction
- ORM: add a built-in `TypeHandler` for `java.util.Date`, mapped as a JDBC `TIMESTAMP` (millisecond precision) for inserts, reads and condition parameters, so legacy entities with `Date` fields no longer fail metadata resolution. New entities should prefer `Instant` / `LocalDateTime` / `LocalDate`

## [1.0.7] - 2026-12-12

### Features
- ORM optimistic locking: `@Version` on a `long`/`int` field makes `updateById` / `updateSelective` bump the column and append `AND <version> = ?`, so two writers racing on the same row cannot both commit; the loser gets `0` affected rows. The in-memory version is bumped immediately in auto commit mode and on commit success inside a transaction (discarded on rollback), so it never runs ahead of the stored row
- `DatabaseManager` accepts a pool size and extra JDBC connection properties, handed to the MySQL / PostgreSQL driver as connection properties rather than URL query parameters (so values need no percent encoding); the previous seven argument constructors remain. `database.jdbc-properties` defaults to empty, and `allowPublicKeyRetrieval=true` is added on demand for MySQL 8 `caching_sha2_password` accounts over a non SSL connection
- `DatabaseManager` applies `journal_mode=WAL`, `busy_timeout=5000` and `synchronous=NORMAL` to SQLite as driver connection properties, so every pooled connection receives them, not only the first one
- `DatabaseManager#buildJdbcUrl(type, host, port, name, dataFolder)` is a pure static helper for the URL alone, so the URL rules can be asserted without a Bukkit runtime
- `@EnableDatabase` (now `@Inherited`) on a plugin main class makes `FloydPlugin` register `DatabaseConfiguration`, which builds the connection pool from the framework owned `database.*` settings and declares the whole ORM chain (`TypeHandlerRegistry`, `EntityMetaRegistry`, `SqlDialect`, `SqlSessionFactory`, `TransactionTemplate`); without the annotation nothing is created, so plugins that do not use a database are unaffected. `OrmOptions` customises the snowflake node and batch size, and a plugin can override any bean by reusing its published name
- `SqlSessionFactory(ConnectionProvider, long, long)` configures the snowflake worker and datacenter ids, so instances sharing a database no longer collide
- `SqlGenerator.selectOne` renders a statement limited to two rows

### Behavior Changes
- `SqlSession#upsert` rejects an entity declaring `@Version`: overwriting a row by primary key would bypass the optimistic lock, use `updateById` instead
- `SqlSession#insert` / `insertIgnore` / `batchInsert` fail fast with `OrmException` when a wrapper (`Long` / `Integer`) `@Version` field is `null`, instead of writing `NULL` that makes every later `AND version = ?` miss
- An increment overflow of a `@Version` field (`int` past its max, `long` past `Long.MAX_VALUE`) throws `OrmException` instead of silently wrapping
- `DatabaseManager#getMinimumIdle` follows the pool size instead of a hard coded two, so a pool size of one is honoured
- `Condition#notIn` rejects an empty collection instead of rendering `1 = 1`: the always true filter let a `DELETE` wipe the whole table
- `LogMessageFormatter` (and therefore `StrUtil#format`) treats `\\{}` as a placeholder and keeps both backslashes, where slf4j only inspected the previous character and dropped one

### Bug Fixes
- `LambdaMetadata` resolves the entity class of a `Condition` method reference through the lambda's own class loader, not the thread context loader: on a Bukkit main thread the context loader is the server loader, which cannot see plugin entities and threw `ClassNotFoundException`
- `batchInsert` rolls back when a value conversion raises a runtime exception instead of committing the chunks already flushed
- `batchInsert` no longer returns a negative row count when the driver reports `SUCCESS_NO_INFO`
- `Condition#or` no longer leaks its flag into the criterion following an ignored empty group
- MySQL `insertIgnore` uses `ON DUPLICATE KEY UPDATE <pk> = <pk>` instead of `INSERT IGNORE`, so only a uniqueness conflict is skipped and a malformed row still fails

### Performance
- `selectOne` reads at most two rows instead of loading the whole result set before detecting a duplicate

### Security
- ORM failure logs print the statement and the parameter count, not the parameter values

## [1.0.6] - 2026-07-19

### Features
- Add parameter-level tab completion support (ee8af52)
- Add declarative parameter binding system for sub-commands (ee9061f)

### Refactors
- Extract command execution into SubCommandExecutor (9705d6c)
- Restructure packages and introduce type converter provider pattern (1992050)
- Optimize the code based on code review (321b483, ea1b6c8)

### Chores
- Optimize Claude Code configuration for readability (873d490)

## [1.0.5] - 2026-05-23

### Features
- Optimize the language matching logic (40fdd6e)
- Modify the default value of i18n configuration (90df139)

### Bug Fixes
- Prevent NPE and reorder initialization in reload flow (ca4e096)
- Compatible with Minecraft version 1.20.6 (2b8f51d)

### Chores
- Add CLAUDE.md (c78f63e)

## [1.0.4] - 2025-06-11

### Features
- Add the i18n module (6f0fe20)
- Support loading language files from an external source (9ed3d76)

### Bug Fixes
- Fix error while language configuration does not exist (1e104ff)

### Refactors
- Reconstruct i18n message provider (8ba1d3e)
- Remove the i18n message cache configuration (27904e5)
- Revise some code review issues (afb0ac6)
- Optimizing the Bean Definition of Configuration Classes (cbb3fcc)
- Add BaseTest (383b022)
- Reconstruct the initialization logic of the log (2eed4ca)

### Documentation
- Add API references and system documentation (4eb72f2)

### Build
- Bump version to 1.0.4 (88d1725)

## [1.0.3] - 2025-03-11

### Features
- Add the simple implementation of command dispatcher (3495f2b)
- Add ORM implementation (aa5c6db)

### Bug Fixes
- Fix some bugs in Command Dispatcher (8992f33)
- Fix test run failed (53c763e)
- Solve the problem of console command permission verification (3fbf2b6)

### Refactors
- Uniformly use the Logger interface and implement parameterized logging (a2094cd)
- Reconstruction of the log module and some issue fixes (9cc6fca)
- Optimize database management and log recording functions (d2e50b4)
- Optimize file IO when import from csv (11ce334)

### Performance
- Optimize the performance of the getAllValues() in TrieNode (e21c5a5)

### Documentation
- Update docs (cd48a32)

### Build
- Bump version to 1.0.3 (1de0099)

## [1.0.2] - 2025-01-27

### Features
- Add command completion with permission check (6dc7486)
- Add partial command completion and string optimization (72dd3b9)
- Add command completion feature (d36c9f4)
- Add date utility class and optimize file utility (c44e8a1)

### Refactors
- Refactor core module serialization, logging and permission handling (a9c8fbd)
- Refactor logging system, remove date comments (d95e99b)

### Build
- Update version to 1.0.2 (2be2036)

## [1.0.1] - 2024-12-05

### Features
- Implement AOP-based permission annotation (91feb58)
- Integrate Spring AOP for permission aspect (9639c59)

### Chores
- Change license to GPLv3 (d670a5d)

## [1.0.0] - 2024-11-21

### Features
- Initial release with core plugin framework
- Spring Framework integration
- Command dispatcher and tab completion
- Database manager with HikariCP and SQL builder
- Permission aspect with annotated permission checking
- ConfigMe-based settings management
- Logging system
