# 连接与配置

`DatabaseManager` 是 HikariCP 连接池（实现 `ConnectionProvider`）。本页覆盖支持的数据库、连接池初始化与连接管理，以及 `@EnableDatabase` 自动装配；SQL 构建器见 [SQL 构建器](/modules/database/sql-builder)，ORM 见 [ORM 映射与读写](/modules/database/orm)。

## 支持的数据库

| 类型 | `DatabaseType` | JDBC URL |
| --- | --- | --- |
| PostgreSQL | `PGSQL` | `jdbc:postgresql://host:port/db` |
| MySQL | `MYSQL` | `jdbc:mysql://host:port/db` |
| SQLite | `SQLITE` | `jdbc:sqlite:<数据目录>/<name>.db`（忽略 host/port） |

SQLite 的数据库文件固定落在插件数据目录，传入的 `name` 是文件名（不含 `.db`）。

## 初始化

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

连接池参数：

| 参数 | 值 |
| --- | --- |
| `maximumPoolSize` | 构造器传入的 `poolSize`（旧构造器为 10） |
| `minimumIdle` | `min(2, poolSize)`，池大小为 1 时即 1 |
| `idleTimeout` | 60 000 ms |
| `connectionTimeout` | 30 000 ms |
| `maxLifetime` | 1 800 000 ms |

`type` 大小写不敏感（内部 `toUpperCase()`），传入未知值会抛 `IllegalArgumentException: Unsupported database type`。

### 连接池大小与 JDBC 参数

```java
// poolSize 必须 >= 1；jdbcProperties 作为连接属性直接交给 MySQL / PostgreSQL 驱动
new DatabaseManager(plugin, "MYSQL", host, port, name, user, pass,
        16, Map.of("sslMode", "DISABLED", "allowPublicKeyRetrieval", "true"));
```

- 参数通过 HikariCP 的驱动连接属性传入，而不是拼进 JDBC URL，因此不需要 URL 百分号编码，含 `&`、`=`、`,`、空格的值（如 `sessionVariables=sql_mode=...`）也能原样送达。
- MySQL 8 的 `caching_sha2_password` 账号在**非 SSL** 连接下可能需要 `allowPublicKeyRetrieval=true`，否则握手失败；它在加密连接上会带来 MITM 风险，因此默认不开启，按需追加。`useSSL` 已 deprecated，建议改用 `sslMode=DISABLED` / `PREFERRED`。
- SQLite 的 URL 是本地文件，调用方传入的 `jdbcProperties` 会被忽略（PRAGMA 由框架内置，见下）。
- `DatabaseManager#buildJdbcUrl(type, host, port, name, dataFolder)` 是纯静态函数，可脱离 Bukkit 断言 URL 拼装规则；连接属性不进入 URL。

### SQLite 专用 PRAGMA

SQLite 连接一律带上 `journal_mode=WAL`、`busy_timeout=5000`、`synchronous=NORMAL`：WAL 让读写不互相阻塞，`busy_timeout` 避免另一连接持锁时立即抛 `SQLITE_BUSY`，`synchronous=NORMAL` 在 WAL 下仍保证提交持久且不每次 fsync。它们作为驱动连接属性设置，**每条新建连接都会生效**（`journal_mode` 写入文件本身，`busy_timeout` / `synchronous` 是 per-connection），因此即便直接使用 `DatabaseManager` 且 `poolSize > 1`，也不会出现只有池里第一条连接有此设置的问题。

::: warning 单实例
`DatabaseManager` 把实例存在**静态字段** `instance` 里，所有 SQL 构建器都通过它判断方言。一个插件同时只能持有一套连接配置；需要多数据源时请自行管理 `DataSource` 并直接使用 JDBC。
:::

## 连接管理

```java
// 取连接（首次调用会自动创建连接池）
try (Connection conn = DatabaseManager.instance.getConnection()) {
    // ...
}

// 重建连接池（改配置后调用）
DatabaseManager.instance.reconnect();

// 关闭
DatabaseManager.instance.close();
```

## 数据库自动装配（`@EnableDatabase`）

在插件主类上标注 `@EnableDatabase`，框架就会创建连接池并装配整套 ORM；不标注则完全不碰数据库（不建连接池、ORM 休眠），只用框架不用数据库的插件零负担。

```java
@EnableDatabase
public class MyPlugin extends FloydPlugin { ... }
```

`FloydPlugin` 检测到该注解后会注册 `DatabaseConfiguration`，它读取框架自带的 `database.*` 配置创建 `DatabaseManager`，并直接声明 `TypeHandlerRegistry`、`EntityMetaRegistry`、`SqlDialect`、`SqlSessionFactory`、`TransactionTemplate` 这几个 ORM Bean —— 全部集中在这一个配置类里。

`database.*` 配置项（框架 `DatabaseSettings` 提供，**仅启用 `@EnableDatabase` 时**才注册，未启用的插件不会生成这些键）：

| 键 | 默认 | 说明 |
| --- | --- | --- |
| `database.type` | `SQLITE` | `SQLITE` / `MYSQL` / `PGSQL`，大小写不敏感 |
| `database.host` / `port` / `name` / `user` / `password` | `127.0.0.1` / `3306` / `floyd` / `root` / 空 | MySQL / PostgreSQL 生效；SQLite 只用 `name` 作为数据目录内文件名 |
| `database.jdbc-properties` | 空 | 作为驱动连接属性传给 MySQL / PostgreSQL（`key=value` 用 `&` 分隔，值无需 URL 编码），SQLite 忽略。MySQL 8 非 SSL 连接按需追加 `allowPublicKeyRetrieval=true`；`useSSL` 已 deprecated，建议改用 `sslMode` |
| `database.pool-size` | `10` | 连接池大小；SQLite 强制为 1 |

自动装配的 Bean：

| Bean 名 | 类型 |
| --- | --- |
| `databaseManager` | `DatabaseManager`（同时是 `ConnectionProvider`） |
| `floydTypeHandlerRegistry` | `TypeHandlerRegistry` |
| `floydEntityMetaRegistry` | `EntityMetaRegistry`（蛇形命名） |
| `floydSqlDialect` | `SqlDialect`（由 `ConnectionProvider#getType()` 推导） |
| `sqlSessionFactory` | `SqlSessionFactory` |
| `transactionTemplate` | `TransactionTemplate`（即 `sqlSessionFactory.transactionTemplate()`） |

插件只需 `@Autowired SqlSessionFactory` / `TransactionTemplate` 即可；任一装配项都可用**同名 Bean** 覆盖。

可调项：定义一个 `OrmOptions` Bean（`workerId` / `datacenterId` / `batchSize` / `idGenerator`）覆盖雪花节点、批大小与 `ASSIGN_ID` 的全局 id 生成器，不定义则用 `OrmOptions.defaults()`（1/1/500，默认雪花生成器）。覆盖任一装配项用**同名 Bean** 声明即可。

实现细节：`DatabaseConfiguration` 有意不加 `@Configuration`（它位于被所有插件扫描的 `com.floyd.core` 下，加了注解会导致未启用的插件也建连接池），而由 `FloydPlugin` 在检测到 `@EnableDatabase` 时显式注册为 lite 配置；由于「被注册」本身就等价于「数据库已启用」，ORM Bean 直接作为它的 `@Bean` 声明即可，无需额外的条件判断或 `BeanDefinitionRegistryPostProcessor`。`DatabaseSettings` 同样由它声明为 Bean（不是 `@Component`），未启用的插件不会生成 `database.*` 配置项。
