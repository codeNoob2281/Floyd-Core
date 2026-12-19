# API Index

Key types by package, limited to the public surface (`com.floyd.core`).

## com.floyd.core

| Type | Description |
| --- | --- |
| `FloydPlugin` | Base plugin: lifecycle, context, static instance and data path |
| `SpringConfig` | Core `@Configuration`: component scan + AOP + permission aspect |
| `PluginConstants` | Constants (`AUTHOR`) |
| `PluginBizException` | Business exception (unchecked) |

### FloydPlugin

| Member | Description |
| --- | --- |
| `static FloydPlugin instance()` | Plugin instance; throws `IllegalStateException` before init |
| `static Path getPluginDataPath()` | Data folder |
| `getApplicationContext()` | Spring context |
| `getPluginName()` | Abstract; plugin name |
| `initialize()` | Abstract; business initialization |
| `cleanup()` | Abstract; teardown |
| `getCustomConfigClasses()` | Custom `@Configuration` classes |
| `getBanner()` | Startup banner |
| `initConfig()` / `initSpringApplication()` | Overridable initialization steps |

## com.floyd.core.command

| Type | Description |
| --- | --- |
| `@SubCommandHandler` | Handler marker declaring the root command |
| `@SubCommandMapping` | Sub-command mapping |
| `CommandDispatcher` | Collects handlers and registers them with Bukkit |
| `CommandHandlerAdapter` | Adapter SPI for other annotation styles |
| `SubCommandHandlerAdapter` | Adapter for `@SubCommandHandler` |
| `CommandHandlerMapping` | Mapping interface (`rootCommand()`, `getMethodHandler(args)`) |
| `MergeableCommandHandlerMapping` | Mergeable mapping |
| `SubCommandHandlerMapping` | Default implementation: trie + longest prefix + fallback |
| `SubCommandMethodHandler` | Single-method handler: permission, binding, invocation |
| `SubCommandExecutor` | Bukkit `CommandExecutor` + `TabCompleter` |
| `SubCommandInvokeResult` | Invocation result (`commandValid`) |
| `CommandCompleter` | Base completer interface |
| `PermCheckCommandCompleter` | Permission-aware completer interface |
| `TrieCommandCompleter` | Trie-backed implementation |
| `CommandDispatcherConfiguration` | Registers the dispatcher and adapters |
| `CommandInvokeException` | Reflective invocation failure |

### CommandHandlerMapping

| Method | Description |
| --- | --- |
| `String rootCommand()` | Root command name |
| `SubCommandMethodHandler getMethodHandler(String[] args)` | Longest-prefix match; `null` when nothing matches |
| `PermCheckCommandCompleter getCommandCompleter()` | Completer |

## com.floyd.core.command.param

| Type | Description |
| --- | --- |
| `@SubCommandParam` | Parameter binding annotation |
| `@SubCommandBody` | POJO binding annotation |
| `ParameterResolver` | Resolves method parameters into `ParameterBinding` at startup |
| `ParameterBinding` | Binding metadata (`BindingType`: `SENDER` / `RAW_ARGS` / `SINGLE_PARAM` / `BODY`) |
| `ParameterBindingException` | Binding failure |
| `ParameterCompleter` | Completer interface (`complete(sender, partial)`) |
| `ParameterCompleterFactory` | Resolves completers by bean name; constants `ONLINE_PLAYERS`, `OFFLINE_PLAYERS` |
| `OnlinePlayersParameterCompleter` | Online player names |
| `OfflinePlayersParameterCompleter` | Offline player names |

## com.floyd.core.permission

| Type | Description |
| --- | --- |
| `@RequiredPermission` | Method permission annotation |
| `PermissionAspect` | AspectJ implementation |
| `PermissionUtil` | `hasPermission(sender, perm)`; blank permission allows |

## com.floyd.core.settings

| Type | Description |
| --- | --- |
| `PluginSettingsHolder` | Settings holder marker (extends ConfigMe `SettingsHolder`) |
| `PluginSettingsManager` | `SettingsManagerImpl` subclass; notifies listeners on reload |
| `SettingsReloadAware` | Reload callback interface |
| `SettingConfiguration` | Binds `<data folder>/config.yml` |
| `LoggingSettings` | `logging.file.enable`, `logging.level` |
| `I18nSettings` | `i18n.locale` |

## com.floyd.core.i18n

| Type | Description |
| --- | --- |
| `I18nMessageHolder` | Message holder marker |
| `LocaleMessage` | Message property: `of(path, default)`, `content(args)` |
| `I18nMessageProvider` | Message provider interface |
| `DefaultI18nMessageProvider` | Default implementation holding the current locale |
| `I18nSettingManager` | `getSettingsManager(locale)`, `reload(locale)`, `reloadAll()` |
| `I18nSettingManagerImpl` | Scans `classpath*:language/*` and the data folder |
| `I18nConfiguration` | Registers i18n beans and injects the provider into `LocaleMessage` |

## com.floyd.core.logging

| Type | Description |
| --- | --- |
| `Logger` | `debug` / `info` / `warn` / `error` |
| `ConsoleLogger` | Console + file implementation |
| `ConsoleLoggerFactory` | Per-class logger cache, `reloadFromConfig(settings)` |
| `LogLevel` | `DEBUG` / `INFO` / `WARNING` / `ERROR` |

## com.floyd.core.database

| Type | Description |
| --- | --- |
| `DatabaseManager` | HikariCP pool, static `instance` |
| `DatabaseType` | `PGSQL` / `MYSQL` / `SQLITE` |
| `Backup` | `exportCsv(...)` / `importCsv(...)` |
| `syntax.Syntax` | `getSql()` |
| `syntax.table.Create` / `Column` | DDL |
| `syntax.Select` / `Insert` / `Update` / `Delete` | CRUD |
| `syntax.show.Show` / `Tables` / `Columns` | Schema queries |
| `syntax.alter.Alter` / `Add` / `Drop` | Schema changes |
| `fields.Field` + `FieldString` / `FieldInteger` / `FieldLong` / `FieldFloat` / `FieldBoolean` / `FieldTimestamp` | Column definitions and value carriers |

### DatabaseManager

| Method | Description |
| --- | --- |
| `new DatabaseManager(plugin, type, host, port, name, user, pass)` | Configures the pool (10 connections) |
| `new DatabaseManager(..., pass, poolSize, jdbcProperties)` | Custom pool size and driver connection properties (`jdbcProperties` goes to the MySQL/PG driver, ignored for SQLite) |
| `set(type, host, port, name, user, pass, poolSize[, jdbcProperties])` | Reconfigure |
| `static buildJdbcUrl(type, host, port, name, dataFolder)` | Pure function, base URL only |
| `getConnection()` | Get a connection, creating the pool lazily |
| `reconnect()` / `close()` | Rebuild / close |
| `getType()` / `getPoolSize()` / `jdbcUrl()` | Current dialect / pool size / JDBC URL |

## com.floyd.core.database.orm

| Type | Description |
| --- | --- |
| `SqlSessionFactory` | ORM entry: `openSession(...)`, `transactionTemplate()`; custom id generator, snowflake node and batch size |
| `SqlSession` | Single connection unit of work: `selectById` / `selectOne` / `selectList` / `count` / `insert` / `insertIgnore` / `upsert` / `updateById` / `updateSelective` / `deleteById` / `delete` / `batchInsert` / `execute` / `query` / `queryForList` / `commit` / `rollback` |
| `TransactionTemplate` | Transaction template: `execute` / `run` / `inTransaction`, nested calls use savepoints |
| `OrmOptions` | `workerId` / `datacenterId` / `batchSize` / `idGenerator` tuning (record) |
| `annotation.Table` / `Id` / `IdStrategy` / `Column` / `Version` / `Enumerated` / `EnumType` / `Convert` | Entity mapping annotations |
| `meta.EntityMeta` / `ColumnMeta` / `EntityMetaRegistry` / `NamingStrategy` / `SnakeCaseNamingStrategy` | Entity metadata and naming |
| `type.TypeHandler` / `TypeHandlerRegistry` (with `type.handler.*` built-ins) | Type handlers |
| `query.Condition` / `Sort` / `SFunction` / `LambdaMetadata` | Conditions and sorting |
| `dialect.SqlDialect` / `SqlDialects` / `SqlAndParams` | Dialects |
| `id.IdGenerator` / `UuidIdGenerator` / `SnowflakeIdGenerator` | Key generators |
| `mapper.RowMapper` / `EntityRowMapper` | Row mapping |
| `sql.SqlGenerator` / `InsertPlan` / `UpdatePlan` | SQL generation (pure functions, assertable without a database) |

## com.floyd.core.inventory

| Type | Description |
| --- | --- |
| `ItemStackSerializer` | `serialize` / `deserialize` |
| `BukkitItemStackSerializer` | Base64 + `serializeAsBytes` |
| `ItemStackSerializeException` / `ItemStackDeserializeException` | Serialization errors |

## com.floyd.core.common

| Package | Types |
| --- | --- |
| `convert` | `TypeConverter`, `TypeConvertProvider`, `DefaultTypeConvertProvider`, `TypeConversionException` |
| `collection` | `Trie`, `TrieNode` |
| `util` | `StrUtil`, `FileUtil`, `DateUtil`, `LogMessageFormatter` |

## com.floyd.core.convert

| Type | Description |
| --- | --- |
| `TypeConvertConfiguration` | Registers every `TypeConvertProvider` bean after startup |
| `PlayerTypeConvertProvider` | `String → Player` via `Bukkit.getPlayer(name)` |
