# 实战：Floyd-Backpack 剖析

[Floyd-Backpack](https://github.com/codeNoob2281/Floyd-Backpack) 是框架的"一号用户"——一个功能完整的玩家背包插件，几乎用到了 Floyd-Core 的每个模块：Spring DI、命令、i18n、配置、日志、物品序列化，以及 1.0.7 新增的数据库与 ORM。本页按"框架能力 → 项目实现"的顺序拆解它，作为落地参考。

## 项目坐标

| 项 | 值 |
| --- | --- |
| artifact | `com.codefish.mc:floyd-backpack:1.3.0-SNAPSHOT` |
| 框架版本 | `floyd-core:1.0.7` |
| 服务端 API | `paper-api:1.21.11-R0.1-SNAPSHOT` |
| 打包 | `maven-shade-plugin`（框架依赖打进去，JDBC 驱动不打） |
| 数据库 | SQLite / MySQL / PostgreSQL |
| 根命令 | `/backpack`（别名 `/bp`） |

::: tip 为什么 JDBC 驱动不打进 jar
三种驱动在 `pom.xml` 里是 `provided`，运行期由 `plugin.yml` 的 `libraries` 从 Maven Central 拉取（首次启动需联网，之后走本地缓存）。这样插件 jar 不会因携带三个驱动而膨胀，也避免与其它插件抢驱动版本。
:::

## 目录结构

```
com.floyd.backpack
├── FloydBackpackPlugin          # 主类，@EnableDatabase + 继承 FloydPlugin
├── BackpackPluginAccessor       # 静态访问器（插件实例 / 数据目录 / reload）
├── command
│   ├── BackpackSubCmdHandler     # 根、open / reload / help / version / save-all、fallback
│   ├── BackpackClearCmdHandler   # clear / clear confirm / clear cancel
│   ├── BackpackUpgradeCmdHandler # upgrade / set-level
│   ├── BackpackMigrateCmdHandler # migrate [--dry-run] [--force]
│   └── completer                 # 参数补全器
├── database                      # BackpackSchema（建表）+ FieldVarchar / FieldText（自定义字段）
├── repository                    # BackpackRepository / BackpackSnapshot / SaveOutcome
│   └── entity                    # BackpackMetaEntity / BackpackItemEntity（ORM 实体）
├── migration                     # LegacyBackpackImporter / LegacyBackpackJson
├── service                       # PlayerBackpackManager / BackpackStateCodec / BackpackLevelConfig / ConfirmOperationManager
├── setting                       # SettingsReloadManager + properties（Upgrade / Autosave / Clear / Migration）
├── message                       # I18nMessageHolder 实现，按命令分文件
└── event / injection / ui / tools / placeholder / constant / enums / economy
```

## 主类

```java
@EnableDatabase
public class FloydBackpackPlugin extends FloydPlugin {

    @Override
    protected void initialize() {
        registerEventListener();        // 把 Spring Bean 交给 Bukkit
        registerPlaceholderExpansion(); // 注册 PAPI 变量（已启用则立即注册，否则由事件兜底）
        scheduleLegacyMigration();      // 1 tick 后异步导入旧 JSON
    }

    @Override
    protected void cleanup() {
        PlayerBackpackManager manager = getApplicationContext().getBean(PlayerBackpackManager.class);
        manager.destroy();
        manager.saveAllBackpack(true);  // 关服前强制落库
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

要点：

1. **`@EnableDatabase` 是数据库开关**。标在主类后，`FloydPlugin` 会注册 `FloydDatabaseConfiguration`，创建 `DatabaseManager` 与整套 ORM Bean（`TypeHandlerRegistry` / `EntityMetaRegistry` / `SqlDialect` / `SqlSessionFactory` / `TransactionTemplate`），并从 `database.*` 读取连接配置。详见[数据库 · ORM 映射与读写](/modules/database/orm)与[数据库 · 自动装配](/modules/database/connection)。
2. **两个包都要扫描**：`com.floyd.backpack` 是自己的 Bean，`com.floyd.core` 是框架 Bean，缺一不可。
3. `cleanup()` 在容器关闭前执行，因此还能安全地 `getBean` 并写库。
4. 自定义横幅由 `getBanner()` 返回 ASCII Art，框架按行输出。

## 命令组织

四个处理器共享根命令 `backpack`，框架自动合并：

| 类 | 子命令 | 权限常量 |
| --- | --- | --- |
| `BackpackSubCmdHandler` | （根）、`open`、`reload`、`help`、`version`、`save-all` | `OPEN_BACKPACK` 等 |
| `BackpackClearCmdHandler` | `clear`、`clear confirm`、`clear cancel` | `CLEAR_BACKPACK` |
| `BackpackUpgradeCmdHandler` | `upgrade`、`set-level` | `UPGRADE_BACKPACK` / `ADMIN_BACKPACK` |
| `BackpackMigrateCmdHandler` | `migrate [--dry-run] [--force]` | `MIGRATE` |

### 根命令与兜底

```java
@SubCommandMapping(commands = {}, permission = PermConstant.OPEN_BACKPACK)
public boolean onRootCmd(CommandSender sender) {
    return onOpenBackpackCmd(sender);   // /backpack 等价于 /backpack open
}

@SubCommandMapping(isFallback = true)
public boolean onErrorCmd(CommandSender sender) {
    onShowHelpCmd(sender);              // 未知子命令打印帮助
    return false;                       // 返回 false 让 Bukkit 也打一遍 usage
}
```

`commands = {}`（默认值）是"根命令本身"，与 `isFallback = true`（未知子命令兜底）是两种不同的映射。

### 多段子命令：二次确认流程

```java
@SubCommandMapping(commands = "clear", permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearBackpackCmd(CommandSender sender) { ... }          // /backpack clear

@SubCommandMapping(commands = {"clear", "confirm"}, permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearConfirmCmd(CommandSender sender) { ... }           // /backpack clear confirm

@SubCommandMapping(commands = {"clear", "cancel"}, permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearCancelCmd(CommandSender sender) { ... }            // /backpack clear cancel
```

`commands` 的每个元素对应命令的一个路径段，Tab 补全自动出现 `confirm` / `cancel`。

### 参数绑定：强类型参数 vs 原始 args

普通参数用 `@SubCommandParam` + 补全器：

```java
@SubCommandMapping(commands = "set-level", permission = PermConstant.ADMIN_BACKPACK)
public void onSetLevelCmd(CommandSender sender,
                          @SubCommandParam(index = 0, description = "target player",
                                  completer = ParameterCompleterFactory.ONLINE_PLAYERS) Player targetPlayer,
                          @SubCommandParam(index = 1, description = "target level",
                                  completer = NamedParameterCompleter.BACKPACK_LEVEL) Integer targetLevel) { ... }
```

需要解析 `--flag` 之类的原始参数时，方法直接声明 `String[] args` 即可，框架把子命令路径之后的参数原样传入：

```java
@SubCommandMapping(commands = "migrate", permission = PermConstant.MIGRATE)
public void onMigrateCmd(CommandSender sender, String[] args) {
    // 解析 --dry-run / --force，然后异步执行
}
```

补全器本身是带 Bean 名的 `@Component`，Bean 名收在 `NamedParameterCompleter.BACKPACK_LEVEL` 常量里，注解不写裸字符串。

## 数据持久化（ORM + 乐观锁）

1.3.0 起背包数据从 JSON 文件迁到数据库：SQLite 用于单体服务器，MySQL / PostgreSQL 用于跨服共库。两张表：

- `floyd_backpack`：一名玩家一行，`player_uuid` 自然主键，含 `level`、`version`（乐观锁）、`updated_at`。
- `floyd_backpack_item`：一个槽位一行，代理自增主键 `id`、`player_uuid`、`slot_index`、`overflow`（降级溢出）、`item_data`（base64）。

### 建表：显式方言 + 自定义字段

```java
@Component
public class BackpackSchema implements InitializingBean {

    public static final String TABLE_BACKPACK = "floyd_backpack";
    public static final String TABLE_ITEM = "floyd_backpack_item";

    @Override
    public void afterPropertiesSet() {
        // 探活：连不上直接让插件启用失败，避免静默创建空背包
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

- `Create.create(databaseType)` 传入**显式方言**，不读 `DatabaseManager.instance`，因此可用文件型 SQLite 直接单测。
- `FieldVarchar` / `FieldText` 是自定义 `Field` 子类：`FieldString` 在 MySQL 下固定 `VARCHAR(255)`，做主键浪费；自定义字段**必须覆写 `getSqlTypeStr(DatabaseType)`**，否则显式方言路径会 NPE（见[数据库 · 建表](/modules/database/sql-builder#建表)）。
- 自增主键按方言选类型：SQLite 的 `AUTOINCREMENT` 只能出现在 `INTEGER PRIMARY KEY` 上（`BIGINT PRIMARY KEY AUTOINCREMENT` 会被拒绝），MySQL 用 `BIGINT AUTO_INCREMENT`，PostgreSQL 用 `SERIAL`。

### 实体映射：`@Table` / `@Id` / `@Version`

```java
@Table("floyd_backpack")
public class BackpackMetaEntity {
    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;   // 自然主键，调用方赋值
    private String playerName;
    private int level;
    @Version
    private long version;        // 首次落库写 1，此后每次成功更新 +1
    private long updatedAt;
}

@Table("floyd_backpack_item")
public class BackpackItemEntity {
    @Id(strategy = IdStrategy.AUTO)
    private Long id;             // 数据库自增代理键，业务不读
    private String playerUuid;
    private Integer slotIndex;
    private Boolean overflow;
    private String itemData;     // base64，与旧 JSON 完全一致
}
```

字段按蛇形策略映射列名（`playerUuid` → `player_uuid`）。物品表每次保存整体删除重插，代理主键只用于定位行。

### 仓储：事务内「乐观锁更新 + 整体替换物品」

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
            // selectList + Condition 方法引用查物品行，按 overflow 分流
            ...
        }
    }

    public SaveOutcome save(BackpackSnapshot snapshot) {
        try {
            long newVersion = transactions.execute(session -> {
                BackpackMetaEntity meta = metaOf(snapshot);
                meta.setUpdatedAt(System.currentTimeMillis());
                int affected = session.updateById(meta);          // 自动追加 AND version = ?
                if (affected == 0) {
                    boolean exists = session.selectById(BackpackMetaEntity.class, snapshot.playerUuid()) != null;
                    if (exists) {
                        // 版本已变（另一实例先写）→ 抛异常整事务回滚
                        throw new StaleBackpackException(snapshot.playerUuid());
                    }
                    meta.setVersion(1L);
                    session.insert(meta);                         // 首次落库
                }
                replaceItems(session, snapshot);                  // 按 Condition 删后 batchInsert
                return meta.getVersion();
            });
            return SaveOutcome.saved(newVersion);
        } catch (StaleBackpackException e) {
            return SaveOutcome.stale();
        }
    }
}
```

要点：

- 元数据行与物品行在同一个 `TransactionTemplate` 事务内写入，其他连接看不到中间态。
- `updateById` 命中 `@Version` 会生成 `AND version = ?`；返回 0 且行仍存在即版本冲突，抛异常回滚，绝不用陈旧内存态覆盖别人的数据。
- 物品替换用 `session.delete(BackpackItemEntity.class, Condition.where(...).eq(BackpackItemEntity::getPlayerUuid, uuid))` + `session.batchInsert(rows)`。
- 历史迁移用两个额外入口：`overwriteIfAbsent`（已存在则跳过，幂等）与 `overwrite`（`--force`，删后以版本 1 重写）。

## 历史数据迁移

旧版把每个玩家存成 `plugins/FloydBackpack/backpack/<uuid>.json`。`LegacyBackpackImporter` 提供三个入口：

- **启动扫描**：主类 `initialize()` 里 1 tick 后异步 `importAll(false, false)`，由 `database.migrate-legacy-files` 控制开关。
- **进服懒导入**：`importOne(uuid)`，防止启动扫描未完成时被空背包覆盖。
- **命令**：`/bp migrate [--dry-run] [--force]`，异步执行、回主线程输出统计。

成功导入的文件移动到 `backpack-legacy-<yyyyMMddHHmmss>/` 归档，失败的保留原地待人工处理。序列化格式与旧 JSON 完全一致（base64），因此迁移无需任何格式转换；超出当前配置容量的槽位归入溢出区，避免丢物品。

## 并发与保存策略

`PlayerBackpackManager` 是"内存缓存 + 数据库持久化"，并发安全是这里的重点：

- 进服 `preload()` **异步读库**（必要时懒迁移），`getBackpack` 在主线程消费预加载快照并反序列化（Bukkit 容器线程安全）。
- 定时 autosave 只保存 dirty 背包：**主线程序列化快照 → 异步落库**，避免主线程 JDBC 卡服。
- `PENDING_SAVES` 记录在途异步保存；退出 / 关服（`flushBackpack` / `saveAllBackpack(force = true)`）前先 `awaitPendingSave`，避免延迟的 autosave 用旧快照覆盖新服数据。
- 落库遇到乐观锁冲突（`SaveOutcome.stale()`）：放弃本地覆盖、记 warn，移除缓存，下次进服从库重读。

## 配置项组织

按业务拆分 `PluginSettingsHolder`，一个文件一类配置（`UpgradeSettings` / `AutosaveSettings` / `CmdClearBackPackSettings` / `MigrationSettings`）。`database.*` 由框架 `DatabaseSettings` 提供，`database.migrate-legacy-files` 是本插件自己的 `MigrationSettings`：

```java
@Component
public class MigrationSettings implements PluginSettingsHolder {

    @Comment("Import legacy plugins/FloydBackpack/backpack/*.json into the database on startup")
    public static final BooleanProperty MIGRATE_LEGACY_FILES =
            newProperty("database.migrate-legacy-files", true);
}
```

最终汇总成一份 `config.yml`（节选）：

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
  jdbc-properties: ''     # MySQL 8 非 SSL 按需加 allowPublicKeyRetrieval=true，或用 sslMode
  pool-size: 10           # SQLite 强制为 1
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

::: tip 关于 jdbc-properties
框架默认把 `database.jdbc-properties` 当**驱动连接属性**传给 MySQL / PostgreSQL（默认空串）。项目示例 `config.yml` 为了兼容 MySQL 8 的 `caching_sha2_password` 显式写了 `useSSL=false&allowPublicKeyRetrieval=true`；只在非 SSL 连接下需要，安全起见按需开启并优先用 `sslMode`。
:::

## 消息组织

按命令拆分 `I18nMessageHolder`，一个命令一个类：

```java
@Component
public class CommandBackpackClearMsg implements I18nMessageHolder {

    public static final LocaleMessage CLEARED =
            LocaleMessage.of("command.backpack.clear.cleared",
                    "§a已从背包中清除 §c{0}§a 个物品。");

    public static final LocaleMessage CONFIRM_DELETE =
            LocaleMessage.of("command.backpack.clear.confirm-delete",
                    "§e请再次输入 §c/backpack clear confirm §e以确认清空。");
}
```

语言文件放 `src/main/resources/language/{en,zh_cn,zh_tw}.yml`，服务器上则位于 `plugins/FloydBackpack/language/`，管理员可直接改后者。

## 重载链路

插件的 `reload()` 是一个很好的"重载清单"范本：

```java
protected synchronized boolean reload() {
    // 1. 配置 + 所有 SettingsReloadAware（如 BackpackLevelConfig 重算等级→容量）
    settingsReloadManager.reload();
    // 2. 依赖配置的定时任务
    confirmOperationManager.reload();
    playerBackpackManager.reloadAutosaveTask();
    // 3. 日志系统（很容易漏）
    ConsoleLoggerFactory.reloadFromConfig(applicationContext.getBean(PluginSettingsManager.class));
    return true;
}
```

::: warning 重载 ≠ 重建表
表结构只在启动时由 `BackpackSchema` 建好，`reload()` 不会重建表；改 `database.*` 连接参数后需要重启服务器（或让插件重新创建连接池）。`logging.*` 也必须显式 `ConsoleLoggerFactory.reloadFromConfig(...)`。
:::

## 踩坑记录

| 现象 | 根因 | 解法 |
| --- | --- | --- |
| 启动即 NPE 在 `CommandDispatcher` | `plugin.yml` 里没有 `backpack` 命令 | 声明根命令（含别名） |
| 命令全部无响应 | `@ComponentScan` 只扫了业务包 | 补上 `com.floyd.core` |
| 启动报 `NoClassDefFoundError: com.mysql.cj.jdbc.Driver` 之类 | JDBC 驱动没在 `plugin.yml` 的 `libraries` 声明，或首次启动无网络 | 在 `libraries` 列出三种驱动，保证首次启动能访问 Maven Central |
| SQLite 建表报 `AUTOINCREMENT` 非法 | 自增列写成了 `BIGINT PRIMARY KEY AUTOINCREMENT` | SQLite 自增列必须是 `INTEGER PRIMARY KEY`，按方言选字段类型 |
| 跨服时两服互相覆盖玩家数据 | 没有并发保护 | 元数据行用 `@Version` 乐观锁；冲突时放弃本地覆盖、下次进服重读 |
| 关服后玩家数据回退 | 退出/关服时还有在途的异步保存没写完 | `flushBackpack` / `saveAllBackpack(true)` 前先 `awaitPendingSave` |
| 旧 JSON 数据被空背包覆盖 | 启动异步迁移还没跑完，玩家已经进服 | 启动异步全量迁移 + 进服 `importOne` 懒导入，先导入再创建内存背包 |
| 改了语言文件没生效 | 服务器上存在旧的 `language/*.yml`，优先级高于 jar 内 | 覆盖数据目录文件或删掉让它重新生成 |
| 改 `logging.level` 无效 | 没有调用 `ConsoleLoggerFactory.reloadFromConfig` | 在 reload 流程里补上 |
| `set-level` 传入离线玩家没提示 | `Player` 转换失败会先抛异常并提示，方法体不会执行 | 提示由框架统一给出，方法内的 `null` 判断只是兜底 |

## 可复用清单

从该项目可以直接抄走的模式：

1. 主类只做"装配"：`@EnableDatabase` + 注册监听器 + 启动异步迁移 + 定义扫描范围。
2. 一个根命令拆多个处理器类，按业务分文件；原始 `--flag` 用 `String[] args` 接收。
3. **把框架 ORM 当仓储用**：实体（`@Table` / `@Id` / `@Version`）+ `SqlSession` / `TransactionTemplate`，事务内做"乐观锁更新 + `batchInsert` 替换子表"。
4. 历史文件迁移三件套：启动异步全量 + 进服懒导入 + 命令手动（`--dry-run` / `--force`），成功后归档。
5. 内存缓存 + 异步写库 + 退出前等待在途保存，兼顾性能与一致性。
6. 权限、消息、配置都收敛成常量类/`@Component`，注解里只引用常量。
7. 重载逻辑集中在一个 `reload()` 方法里，顺序固定：配置 → 派生状态 → 定时任务 → 日志。
8. `cleanup()` 里保存数据，`onDisable` 之后框架才关闭容器。

## 下一步

- [数据库 · ORM 映射与读写](/modules/database/orm)：实体、会话、事务与乐观锁
- [数据库 · 自动装配](/modules/database/connection)：`@EnableDatabase` 与 `database.*`
- [命令系统](/modules/command)：完整注解参考
- [配置管理](/guide/configuration)：`PluginSettingsHolder` 细节
