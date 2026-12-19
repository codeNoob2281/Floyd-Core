# In Action: Floyd-Backpack Walkthrough

[Floyd-Backpack](https://github.com/codeNoob2281/Floyd-Backpack) is the framework's first real user — a complete player backpack plugin that exercises nearly every Floyd-Core module: Spring DI, commands, i18n, configuration, logging, item serialization, and the database + ORM added in 1.0.7. This page walks through it capability by capability as an implementation reference.

## Project Facts

| Item | Value |
| --- | --- |
| artifact | `com.codefish.mc:floyd-backpack:1.3.0-SNAPSHOT` |
| Framework version | `floyd-core:1.0.7` |
| Server API | `paper-api:1.21.11-R0.1-SNAPSHOT` |
| Packaging | `maven-shade-plugin` (framework bundled, JDBC drivers not) |
| Database | SQLite / MySQL / PostgreSQL |
| Root command | `/backpack` (alias `/bp`) |

::: tip Why the JDBC drivers are not shaded
The three drivers are `provided` in `pom.xml` and loaded at runtime by the `libraries` block of `plugin.yml` from Maven Central (the first start needs network, then the local cache). This keeps the plugin jar small and avoids fighting other plugins over driver versions.
:::

## Layout

```
com.floyd.backpack
├── FloydBackpackPlugin          # main class: @EnableDatabase + extends FloydPlugin
├── BackpackPluginAccessor       # static accessor (plugin instance / data path / reload)
├── command
│   ├── BackpackSubCmdHandler     # root, open / reload / help / version / save-all, fallback
│   ├── BackpackClearCmdHandler   # clear / clear confirm / clear cancel
│   ├── BackpackUpgradeCmdHandler # upgrade / set-level
│   ├── BackpackMigrateCmdHandler # migrate [--dry-run] [--force]
│   └── completer                 # parameter completers
├── database                      # BackpackSchema (DDL) + FieldVarchar / FieldText (custom fields)
├── repository                    # BackpackRepository / BackpackSnapshot / SaveOutcome
│   └── entity                    # BackpackMetaEntity / BackpackItemEntity (ORM entities)
├── migration                     # LegacyBackpackImporter / LegacyBackpackJson
├── service                       # PlayerBackpackManager / BackpackStateCodec / BackpackLevelConfig / ConfirmOperationManager
├── setting                       # SettingsReloadManager + properties (Upgrade / Autosave / Clear / Migration)
├── message                       # I18nMessageHolder implementations, one per command
└── event / injection / ui / tools / placeholder / constant / enums / economy
```

## Main Class

```java
@EnableDatabase
public class FloydBackpackPlugin extends FloydPlugin {

    @Override
    protected void initialize() {
        registerEventListener();        // hand Spring beans to Bukkit
        registerPlaceholderExpansion(); // register the PAPI expansion (immediately if loaded, else via the enable event)
        scheduleLegacyMigration();      // import legacy JSON one tick later, asynchronously
    }

    @Override
    protected void cleanup() {
        PlayerBackpackManager manager = getApplicationContext().getBean(PlayerBackpackManager.class);
        manager.destroy();
        manager.saveAllBackpack(true);  // force a flush before shutdown
    }

    @Override
    protected List<Class<?>> getCustomConfigClasses() {
        return List.of(SpringApplication.class);
    }

    @Configuration
    @ComponentScan(basePackages = {"com.floyd.backpack", "com.floyd.core"})
    public static class SpringApplication { }
}
```

Takeaways:

1. **`@EnableDatabase` is the database switch.** With it on the main class, `FloydPlugin` registers `FloydDatabaseConfiguration`, which creates `DatabaseManager` and the whole ORM chain (`TypeHandlerRegistry` / `EntityMetaRegistry` / `SqlDialect` / `SqlSessionFactory` / `TransactionTemplate`) and reads the `database.*` connection settings. See [Database · ORM mapping and CRUD](/en/modules/database/orm) and [Database · auto-configuration](/en/modules/database/connection).
2. **Both packages are scanned.** `com.floyd.backpack` holds the plugin beans, `com.floyd.core` the framework beans — omitting either breaks wiring.
3. `cleanup()` runs before the context closes, so `getBean` and data flushing are still safe.
4. The ASCII banner comes from overriding `getBanner()`; the framework logs it line by line.

## Command Organization

Four handlers share the `backpack` root command; the framework merges them:

| Class | Sub-commands | Permission constants |
| --- | --- | --- |
| `BackpackSubCmdHandler` | (root), `open`, `reload`, `help`, `version`, `save-all` | `OPEN_BACKPACK` etc. |
| `BackpackClearCmdHandler` | `clear`, `clear confirm`, `clear cancel` | `CLEAR_BACKPACK` |
| `BackpackUpgradeCmdHandler` | `upgrade`, `set-level` | `UPGRADE_BACKPACK` / `ADMIN_BACKPACK` |
| `BackpackMigrateCmdHandler` | `migrate [--dry-run] [--force]` | `MIGRATE` |

### Root Mapping and Fallback

```java
@SubCommandMapping(commands = {}, permission = PermConstant.OPEN_BACKPACK)
public boolean onRootCmd(CommandSender sender) {
    return onOpenBackpackCmd(sender);   // /backpack behaves like /backpack open
}

@SubCommandMapping(isFallback = true)
public boolean onErrorCmd(CommandSender sender) {
    onShowHelpCmd(sender);              // unknown sub-command prints help
    return false;                       // returning false also lets Bukkit print usage
}
```

Note the difference: `commands = {}` (the default) maps the bare root command, while `isFallback = true` catches unknown sub-commands.

### Multi-segment Paths: A Confirmation Flow

```java
@SubCommandMapping(commands = "clear", permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearBackpackCmd(CommandSender sender) { ... }          // /backpack clear

@SubCommandMapping(commands = {"clear", "confirm"}, permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearConfirmCmd(CommandSender sender) { ... }           // /backpack clear confirm

@SubCommandMapping(commands = {"clear", "cancel"}, permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearCancelCmd(CommandSender sender) { ... }            // /backpack clear cancel
```

Each array element is one path segment, and tab completion surfaces `confirm` / `cancel` automatically.

### Parameter Binding: Typed Params vs Raw Args

Typed parameters use `@SubCommandParam` plus a completer:

```java
@SubCommandMapping(commands = "set-level", permission = PermConstant.ADMIN_BACKPACK)
public void onSetLevelCmd(CommandSender sender,
                          @SubCommandParam(index = 0, description = "target player",
                                  completer = ParameterCompleterFactory.ONLINE_PLAYERS) Player targetPlayer,
                          @SubCommandParam(index = 1, description = "target level",
                                  completer = NamedParameterCompleter.BACKPACK_LEVEL) Integer targetLevel) { ... }
```

When a sub-command needs to parse `--flag`-style options, declare `String[] args` instead and the framework passes the raw arguments after the sub-command path:

```java
@SubCommandMapping(commands = "migrate", permission = PermConstant.MIGRATE)
public void onMigrateCmd(CommandSender sender, String[] args) {
    // parse --dry-run / --force, then run asynchronously
}
```

The completer itself is a named `@Component`; bean names live in `NamedParameterCompleter.BACKPACK_LEVEL` so annotations never contain raw strings.

## Persistence (ORM + Optimistic Locking)

Since 1.3.0 the backpack data lives in a database: SQLite for a single server, MySQL / PostgreSQL for a shared cross-server store. Two tables:

- `floyd_backpack`: one row per player, `player_uuid` as the natural key, with `level`, `version` (optimistic lock) and `updated_at`.
- `floyd_backpack_item`: one row per slot, an auto-increment surrogate `id`, `player_uuid`, `slot_index`, `overflow` (downgrade overflow) and `item_data` (base64).

### DDL: Explicit Dialect + Custom Fields

```java
@Component
public class BackpackSchema implements InitializingBean {

    public static final String TABLE_BACKPACK = "floyd_backpack";
    public static final String TABLE_ITEM = "floyd_backpack_item";

    @Override
    public void afterPropertiesSet() {
        // health check: fail the plugin enable early instead of silently creating empty backpacks
        try (var ignored = connectionProvider.getConnection()) { ... }
        createTables();
    }

    private Create createBackpackTable() {
        Create create = Create.create(databaseType).table(TABLE_BACKPACK);
        create.column(new FieldVarchar("player_uuid", 36)).primary().notNull();
        create.column(new FieldVarchar("player_name", 64)).notNull();
        create.column(new FieldInteger("level")).notNull();
        create.column(new FieldLong("version")).notNull();
        create.column(new FieldLong("updated_at")).notNull();
        return create;
    }
}
```

- `Create.create(databaseType)` takes an **explicit dialect** and does not read `DatabaseManager.instance`, so it can be unit tested against a file SQLite.
- `FieldVarchar` / `FieldText` are custom `Field` subclasses: `FieldString` renders a fixed `VARCHAR(255)` on MySQL, too wasteful for a key; a custom field **must override `getSqlTypeStr(DatabaseType)`**, otherwise the explicit-dialect path throws NPE (see [Database · Creating tables](/en/modules/database/sql-builder#creating-tables)).
- The auto-increment key depends on the dialect: SQLite's `AUTOINCREMENT` is only allowed on `INTEGER PRIMARY KEY` (`BIGINT PRIMARY KEY AUTOINCREMENT` is rejected), MySQL uses `BIGINT AUTO_INCREMENT`, PostgreSQL uses `SERIAL`.

### Entity Mapping: `@Table` / `@Id` / `@Version`

```java
@Table("floyd_backpack")
public class BackpackMetaEntity {
    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;   // natural key, assigned by the caller
    private String playerName;
    private int level;
    @Version
    private long version;        // 1 on first insert, +1 on every successful update
    private long updatedAt;
}

@Table("floyd_backpack_item")
public class BackpackItemEntity {
    @Id(strategy = IdStrategy.AUTO)
    private Long id;             // database generated surrogate key, never read by business code
    private String playerUuid;
    private Integer slotIndex;
    private Boolean overflow;
    private String itemData;     // base64, identical to the legacy JSON
}
```

Fields map to columns through the snake case strategy (`playerUuid` → `player_uuid`). The item table is fully deleted and re-inserted on every save; the surrogate key is only used to address rows.

### Repository: Optimistic Update + Item Replacement in One Transaction

```java
@Component
public class BackpackRepository {
    private final SqlSessionFactory sessionFactory;
    private final TransactionTemplate transactions;

    public Optional<BackpackSnapshot> load(String playerUuid) {
        try (SqlSession session = sessionFactory.openSession()) {
            BackpackMetaEntity meta = session.selectById(BackpackMetaEntity.class, playerUuid);
            if (meta == null) {
                return Optional.empty();
            }
            // selectList + Condition method references, splitting normal items and overflow rows
            ...
        }
    }

    public SaveOutcome save(BackpackSnapshot snapshot) {
        try {
            long newVersion = transactions.execute(session -> {
                BackpackMetaEntity meta = metaOf(snapshot);
                meta.setUpdatedAt(System.currentTimeMillis());
                int affected = session.updateById(meta);          // appends AND version = ?
                if (affected == 0) {
                    boolean exists = session.selectById(BackpackMetaEntity.class, snapshot.playerUuid()) != null;
                    if (exists) {
                        // version changed (another instance wrote first) -> roll the whole transaction back
                        throw new StaleBackpackException(snapshot.playerUuid());
                    }
                    meta.setVersion(1L);
                    session.insert(meta);                         // first insert
                }
                replaceItems(session, snapshot);                  // delete by Condition, then batchInsert
                return meta.getVersion();
            });
            return SaveOutcome.saved(newVersion);
        } catch (StaleBackpackException e) {
            return SaveOutcome.stale();
        }
    }
}
```

Takeaways:

- The metadata row and the item rows are written in the same `TransactionTemplate` transaction; other connections never see the intermediate state.
- `updateById` on a `@Version` entity renders `AND version = ?`; `0` affected with the row still present means a version conflict — throw to roll back and never overwrite someone else's write with a stale in-memory copy.
- Items are replaced with `session.delete(BackpackItemEntity.class, Condition.where(...).eq(BackpackItemEntity::getPlayerUuid, uuid))` followed by `session.batchInsert(rows)`.
- Migration uses two extra entry points: `overwriteIfAbsent` (skip when present, idempotent) and `overwrite` (`--force`, delete then rewrite with version 1).

## Legacy Data Migration

The old version stored each player as `plugins/FloydBackpack/backpack/<uuid>.json`. `LegacyBackpackImporter` exposes three entry points:

- **Startup scan**: the main class calls `importAll(false, false)` asynchronously one tick after `initialize()`, gated by `database.migrate-legacy-files`.
- **Lazy import on join**: `importOne(uuid)`, so a player joining before the scan finishes is not overwritten by an empty backpack.
- **Command**: `/bp migrate [--dry-run] [--force]`, run asynchronously with the summary reported back on the main thread.

Successfully imported files move to `backpack-legacy-<yyyyMMddHHmmss>/`; failures stay in place for manual handling. The serialization format is identical to the legacy JSON (base64), so migration needs no conversion; slots beyond the current capacity go to the overflow map so no item is lost.

## Concurrency and Save Strategy

`PlayerBackpackManager` is "in-memory cache + database persistence"; concurrency safety is the core here:

- On join, `preload()` **reads the database asynchronously** (lazy-migrating if needed); `getBackpack` consumes the preloaded snapshot on the main thread and deserializes it (Bukkit's container thread safety).
- The periodic autosave only saves dirty backpacks: **serialize on the main thread → persist asynchronously**, keeping JDBC off the main thread.
- `PENDING_SAVES` tracks in-flight async saves; quit / shutdown (`flushBackpack` / `saveAllBackpack(force = true)`) waits via `awaitPendingSave` first, so a delayed autosave never overwrites newer server data.
- On an optimistic-lock conflict (`SaveOutcome.stale()`): drop the local overwrite, log a warning, evict the cache, and reload from the database on the next join.

## Configuration Layout

Settings are split per business area, one file per concern (`UpgradeSettings` / `AutosaveSettings` / `CmdClearBackPackSettings` / `MigrationSettings`). `database.*` comes from the framework's `DatabaseSettings`; `database.migrate-legacy-files` is this plugin's own `MigrationSettings`:

```java
@Component
public class MigrationSettings implements PluginSettingsHolder {

    @Comment("Import legacy plugins/FloydBackpack/backpack/*.json into the database on startup")
    public static final BooleanProperty MIGRATE_LEGACY_FILES =
            newProperty("database.migrate-legacy-files", true);
}
```

They merge into a single `config.yml` (excerpt):

```yaml
logging:
  file:
    enable: true
  level: INFO
i18n:
  locale: zh_cn
database:
  type: SQLITE            # SQLITE / MYSQL / PGSQL
  host: 127.0.0.1
  port: 3306
  name: floyd_backpack
  user: root
  password: ''
  jdbc-properties: ''     # add allowPublicKeyRetrieval=true on demand for MySQL 8 non-SSL, or use sslMode
  pool-size: 10           # SQLite is forced to 1
  migrate-legacy-files: true
autosave:
  enable: true
  interval: 300000
upgrade:
  enabled: true
  max-level: 10
  max-slots: 1024
  levels: [ 15, 25, 35, 53, 65, 73, 128, 156, 256, 516 ]
  costs: [ 50000, 160000, 460000, 510000, 580000, 675000, 712000, 1840000, 2920000 ]
```

::: tip About jdbc-properties
The framework passes `database.jdbc-properties` to the MySQL / PostgreSQL driver as **connection properties** (empty by default). The sample `config.yml` writes `useSSL=false&allowPublicKeyRetrieval=true` explicitly to support MySQL 8 `caching_sha2_password`; it is only needed for non-SSL connections, so enable it on demand and prefer `sslMode`.
:::

## Message Layout

Messages are split per command, one `I18nMessageHolder` per file:

```java
@Component
public class CommandBackpackClearMsg implements I18nMessageHolder {

    public static final LocaleMessage CLEARED =
            LocaleMessage.of("command.backpack.clear.cleared",
                    "§aCleared §c{0}§a items from your backpack.");

    public static final LocaleMessage CONFIRM_DELETE =
            LocaleMessage.of("command.backpack.clear.confirm-delete",
                    "§eRun §c/backpack clear confirm §eto confirm.");
}
```

Language files ship in `src/main/resources/language/{en,zh_cn,zh_tw}.yml`; on the server they live in `plugins/FloydBackpack/language/`, where admins can edit them directly.

## Reload Chain

The plugin's `reload()` is a good template for a complete reload:

```java
protected synchronized boolean reload() {
    // 1. Config plus every SettingsReloadAware (e.g. BackpackLevelConfig recomputes level -> capacity)
    settingsReloadManager.reload();
    // 2. Scheduled tasks that depend on config
    confirmOperationManager.reload();
    playerBackpackManager.reloadAutosaveTask();
    // 3. Logging (easy to forget)
    ConsoleLoggerFactory.reloadFromConfig(applicationContext.getBean(PluginSettingsManager.class));
    return true;
}
```

::: warning Reload is not a schema rebuild
Tables are created once at startup by `BackpackSchema`; `reload()` does not rebuild them. After changing `database.*` connection settings, restart the server (or recreate the pool). `logging.*` also needs an explicit `ConsoleLoggerFactory.reloadFromConfig(...)`.
:::

## Pitfall Log

| Symptom | Root cause | Fix |
| --- | --- | --- |
| NPE in `CommandDispatcher` at startup | `backpack` missing from `plugin.yml` | Declare the root command (with aliases) |
| No command responds | `@ComponentScan` only covered the business package | Add `com.floyd.core` |
| Startup error `NoClassDefFoundError: com.mysql.cj.jdbc.Driver` | Driver not declared in `plugin.yml` `libraries`, or first start had no network | List all three drivers in `libraries` and allow outbound access to Maven Central on first start |
| SQLite DDL fails on `AUTOINCREMENT` | The auto-increment column was declared `BIGINT PRIMARY KEY AUTOINCREMENT` | On SQLite it must be `INTEGER PRIMARY KEY`; pick the field type per dialect |
| Two servers overwrite each other's player data | No concurrency guard | Use `@Version` on the metadata row; on conflict drop the local overwrite and reload on next join |
| Player data rolls back after shutdown | An in-flight async save was still running at quit/shutdown | `awaitPendingSave` before `flushBackpack` / `saveAllBackpack(true)` |
| Legacy JSON overwritten by an empty backpack | The async startup migration had not finished when the player joined | Async full migration on startup + lazy `importOne` on join, importing before creating the in-memory backpack |
| Language edits have no effect | Old `language/*.yml` in the data folder wins over the jar | Overwrite the data folder files or delete them to regenerate |
| `logging.level` changes ignored | `ConsoleLoggerFactory.reloadFromConfig` never called | Add it to the reload flow |
| `set-level` with an offline player shows no custom message | `Player` conversion fails first and the framework reports it | The framework message is authoritative; the `null` check in the method is only a safety net |

## Reusable Patterns

Directly portable ideas from this project:

1. The main class only wires things: `@EnableDatabase` + register listeners + start the async migration + declare the scan scope.
2. Split one root command across several handler classes, one file per business area; accept `--flag` options through `String[] args`.
3. **Use the framework ORM as a repository**: entities (`@Table` / `@Id` / `@Version`) + `SqlSession` / `TransactionTemplate`, doing an optimistic update plus `batchInsert` child replacement inside one transaction.
4. The legacy migration trio: async full migration on startup + lazy import on join + a manual command (`--dry-run` / `--force`), archiving files on success.
5. In-memory cache + async persistence + waiting for in-flight saves before quit — balancing performance and consistency.
6. Collapse permissions, messages and settings into constants or `@Component` classes, referencing only constants from annotations.
7. Centralize reload in one `reload()` method with a fixed order: config → derived state → scheduled tasks → logging.
8. Flush data in `cleanup()`, because the framework closes the context right after `onDisable`.

## Next Steps

- [Database · ORM mapping and CRUD](/en/modules/database/orm): entities, sessions, transactions and optimistic locking
- [Database · auto-configuration](/en/modules/database/connection): `@EnableDatabase` and `database.*`
- [Command System](/en/modules/command): the full annotation reference
- [Configuration](/en/guide/configuration): `PluginSettingsHolder` in detail
