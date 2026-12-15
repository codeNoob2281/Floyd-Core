# 数据库

数据库模块由两部分组成：`DatabaseManager`（HikariCP 连接池）与一组轻量 SQL 构建器（`Create` / `Select` / `Insert` / `Update` / `Delete` / `Show` / `Alter`）。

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

## 字段类型

所有 SQL 构建器都以 `Field` 描述列，而不是裸字符串。每种字段同时提供两个类型名：

- `getSqlTypeStr()`：当前方言下的建表类型
- `getUnifyTypeStr()`：跨库统一类型名（`STRING` / `INTEGER` / `LONG` / `FLOAT` / `BOOLEAN` / `TIMESTAMP`），CSV 备份使用

| 字段类 | Java 类型 | 统一类型 |
| --- | --- | --- |
| `FieldString` | `String` | `STRING` |
| `FieldInteger` | `Integer` | `INTEGER` |
| `FieldLong` | `Long` | `LONG` |
| `FieldFloat` | `Float` | `FLOAT` |
| `FieldBoolean` | `Boolean` | `BOOLEAN` |
| `FieldTimestamp` | `java.sql.Timestamp` | `TIMESTAMP` |

字段既可以是"列定义"（只有名字），也可以是"值载体"（名字 + 值）：

```java
// 列定义：用于建表、查询、WHERE 之外的元信息
FieldLong id = new FieldLong("id");

// 值载体：用于 INSERT / UPDATE
FieldString name = new FieldString("name", "Steve");
```

## 建表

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

`Column` 的修饰方法：

| 方法 | 生成的片段 |
| --- | --- |
| `primary()` | `PRIMARY KEY` |
| `serial()` | `AUTOINCREMENT`（SQLite）/ `AUTO_INCREMENT`（MySQL）/ `SERIAL`（PG） |
| `notNull()` | `NOT NULL` |
| `unique()` | `UNIQUE` |
| `unique(Field<?>...)` | 组合唯一键 `UNIQUE (a, b)` |
| `defaultSqlVal("1")` | `DEFAULT 1`（原样拼进 SQL，注意注入风险） |
| `foreign(table, column)` | `REFERENCES table(col) ON DELETE CASCADE` |

`CREATE TABLE` 语句自带 `IF NOT EXISTS`，可重复执行。

`Create.create()` / `Column.of(field)` 的方言取自 `DatabaseManager.instance`。不在 Bukkit 环境（CLI 工具、测试、demo）时用显式方言的重载，连接由调用方持有：

```java
Create backpack = Create.create(DatabaseType.SQLITE).table("player_backpack");
backpack.column(new FieldInteger("id")).primary().serial();   // column(Field) 按该语句的方言渲染
backpack.column(new FieldString("player_uuid")).notNull();

try (Connection connection = provider.getConnection()) {
    backpack.execute(connection);   // 只执行，不关闭传入的连接
}
System.out.println(backpack.getSql());
```

`Create.create(DatabaseType)`、`Column.of(Field, DatabaseType)` 与内置字段的 `Field#getSqlTypeStr(DatabaseType)` 都不读单例，因此可脱离 `DatabaseManager` 使用。`Field#getSqlTypeStr(DatabaseType)` 的默认实现回落到 `getSqlTypeStr()`，而自定义 `Field` 子类通常在这个方法里读 `DatabaseManager.instance`，所以**自定义字段必须覆写该重载**，否则显式方言路径仍会 NPE。

## 查询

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

| 方法 | 说明 |
| --- | --- |
| `select(Field<?>...)` | 要查询的列；不传时生成 `SELECT *`，但结果集解析需要列定义，建议显式传入 |
| `from(String)` | 表名 |
| `where(String, Object...)` | 条件 + 占位参数（`?` 由 `PreparedStatement` 绑定） |
| `where(String)` | 无参数条件 |
| `ascend(String)` / `descend(String)` | 排序，可同时使用 |
| `execute()` | 返回 `List<Map<String, Field<?>>>`，键为列名 |

::: warning 结果集按列定义解析
`execute()` 用你传入的 `Field` 实例决定如何读取每一列（`getString` / `getInt` / ...）。传入的列必须真实存在，否则会抛 `SQLException`。
:::

## 插入

```java
Map<String, Field<?>> inserted = Insert.insert()
        .into("player_backpack")
        .values(new FieldString("player_uuid", uuid),
                new FieldInteger("level", 1))
        .returning(new FieldLong("id"))
        .execute();

long newId = (Long) inserted.get("id").getValue();
```

| 方法 | 说明 |
| --- | --- |
| `values(Field<?>...)` | 列名 + 值（值来自 `Field#getValue()`） |
| `returning(Field<?>...)` | 返回自增/生成的列 |
| `onConflict(String...)` | 冲突列 |
| `doNothing()` | 冲突时忽略（PG/SQLite `ON CONFLICT DO NOTHING`，MySQL `INSERT IGNORE`） |
| `doUpdate()` | 冲突时更新（PG/SQLite `ON CONFLICT ... DO UPDATE SET`，MySQL `ON DUPLICATE KEY UPDATE`） |

方言差异由构建器内部处理：

- PG / SQLite 使用 `RETURNING`，一次往返拿到结果；
- MySQL 没有 `RETURNING`，改用 `LAST_INSERT_ID()` 再按 `id = ?` 回查一次。

::: warning MySQL 的自增列必须叫 id
MySQL 的回查逻辑硬编码了 `where("id = ?", id)`，因此 `returning(...)` 在 MySQL 下要求主键列名为 `id`。
:::

## 更新与删除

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

两者都返回受影响行数。`Update` 的 `set` 参数顺序与 `where` 参数顺序会被正确拼接（`SET` 值在前，`WHERE` 值在后）。

## 结构查询与变更

```java
// 表列表
List<String> tables = Show.show().tables().execute();

// 列信息：列名 → 字段定义（类型由方言映射回来）
Map<String, Field<?>> columns = Show.show().columns().from("player_backpack").execute();

// 加列 / 删列（幂等：已存在/不存在时直接返回）
Alter.alter().table("player_backpack")
        .add().column(Column.of(new FieldTimestamp("updated_at"))).execute();

Alter.alter().table("player_backpack")
        .drop().column(new FieldTimestamp("updated_at")).execute();
```

`Add` / `Drop` 执行前会先查一次列信息，因此可以安全地放进启动初始化流程当作"轻量迁移"。

## CSV 备份

```java
// 导出：第一行列名，第二行统一类型名，之后是数据
Backup.exportCsv("player_backpack", new File(dataDir, "backpack.csv"), "id");

// 导入：按第二行的类型名重建 Field，冲突则跳过（onConflict + doNothing）
Backup.importCsv("player_backpack", new File(dataDir, "backpack.csv"), "id");
```

导出使用 `getUnifyTypeStr()`，因此 CSV 可以跨数据库迁移（PG → SQLite 等）。

## 注意事项

| 事项 | 说明 |
| --- | --- |
| 事务 | 每个构建器各自 `getConnection()` 并自动提交，**构建器本身不支持跨语句事务**。需要事务请使用下方 ORM 的 `TransactionTemplate`（或自行取连接并 `setAutoCommit(false)`） |
| SQL 注入 | `where` 的占位参数走 `PreparedStatement`；但 `defaultSqlVal`、表名、列名是字符串拼接，不要传入外部输入 |
| 连接泄漏 | 构建器内部都用 try-with-resources，但 `Select#execute` 的 `ResultSet` 未显式关闭（随连接关闭），长事务场景请自行管理 |
| 线程 | 所有 JDBC 调用都是**阻塞**的。在 Bukkit 主线程上执行大查询会卡服，建议放到异步调度器 |
| 方言 | 所有构建器都在方法入口读 `DatabaseManager.instance.getType()`，未初始化会 NPE |

## ORM 映射与读写

> 上面的 SQL 构建器每条语句自主提交、不支持跨语句事务。需要 PO ↔ 表映射、条件查询或事务时，使用下面的 ORM。

`com.floyd.core.database.orm` 在 SQL 构建器之上提供一层轻量 ORM。入口是 `SqlSessionFactory`（`@EnableDatabase` 会自动装配一个）：

```java
SqlSessionFactory factory = new SqlSessionFactory(databaseManager);
TransactionTemplate transactions = factory.transactionTemplate();

// 自动提交：每条语句独立提交
try (SqlSession session = factory.openSession()) {
    session.insert(entity);
}

// 事务：同一连接、成功提交、异常回滚；嵌套调用只建 savepoint
transactions.run(session -> {
    session.insert(first);
    session.updateById(first);
});
```

`SqlSession` 非线程安全，必须用完即关，优先通过 `TransactionTemplate` 使用。另一个构造器 `SqlSessionFactory(provider, workerId, datacenterId)` 用于指定雪花节点；批大小默认 500，可用 5 参构造器或 `OrmOptions` 覆盖。

### 实体映射

```java
@Table("player_backpack")               // 必填，允许 schema.table
public class PlayerBackpack {
    @Id(strategy = IdStrategy.INPUT)    // 必填且恰好一个
    private String playerUuid;
    @Column("display_name")             // 可选：列名与约定不同时
    private String name;
    @Column(ignore = true)              // 不持久化的派生字段
    private int cachedTotal;
    @Enumerated(EnumType.ORDINAL)       // 枚举存储方式，默认 NAME
    private Switch state;
    private Instant createdAt;          // 内置类型处理器
}
```

- 无 `@Column` 的字段按 `SnakeCaseNamingStrategy` 映射列名（`createdAt` → `created_at`）。
- `static` / `transient` / `@Column(ignore = true)` 字段不参与映射；数据库生成的主键自动不参与 `INSERT`。
- 类必须是具体类；缺 `@Table`/`@Id`、列名冲突、多个 `@Id` 或 `@Version` 等在首次构建元数据时抛 `EntityMappingException`。
- `@Column(insertable = false)` / `updatable = false` 可让某列不参与 `INSERT` / `UPDATE`。
- `@Convert(MyConverter.class)` 用 `ValueConverter` 把任意类型转成可入库的值（如 `List<ItemStack>` 存 JSON），转换器需公共无参构造器。

### 主键策略（`IdStrategy`）

| 策略 | 说明 |
| --- | --- |
| `AUTO` | 数据库自增；字段为 `Long` / `Integer`，插入后回读 |
| `INPUT` | 调用方赋值，不生成 |
| `UUID` | 字段为 `null` 时生成随机 `UUID` |
| `SNOWFLAKE` | 字段为 `null` 时生成雪花 `Long`；多实例共享库需不同 worker/datacenter id |

`AUTO` 主键的实体不能用 `upsert`（需要已赋值的键）。

### 内置字段类型

`TypeHandlerRegistry` 默认注册：`String`、`Integer`、`Long`、`Double`、`Float`、`Boolean`、`BigDecimal`、`UUID`、`byte[]`、`Instant`、`LocalDateTime`、`LocalDate`、`java.util.Date`，以及枚举（`@Enumerated`）。基本类型自动装箱匹配；其他类型用 `@Convert` 或注册自定义 `TypeHandler`。

`java.util.Date` 按 JDBC `TIMESTAMP`（毫秒精度）映射：写入与条件参数都转成 `java.sql.Timestamp`，读取兼容驱动返回的 `Timestamp` / `java.sql.Date` / `LocalDateTime` / `Instant` / 数字 / 字符串。该支持用于兼容遗留实体，新实体优先使用 `Instant` / `LocalDateTime` / `LocalDate`。

### CRUD（`SqlSession`）

| 方法 | 说明 |
| --- | --- |
| `selectById(type, id)` | 主键查询，不存在返回 `null` |
| `selectOne(type, condition)` | 最多一行；多于一行抛 `OrmException` |
| `selectList(type, condition[, sort])` | 多行查询 |
| `count(type, condition)` | 计数 |
| `insert(entity)` | 插入，回填生成的键 |
| `insertIgnore(entity)` | 唯一键冲突时跳过，其他约束错误仍抛 |
| `upsert(entity)` | 主键存在则更新；`@Version` 实体拒绝 |
| `updateById(entity)` | 更新全部可更新列 |
| `updateSelective(entity)` | 只更新非 `null` 字段（包装类型；基本类型始终写） |
| `deleteById(type, id)` / `delete(type, condition)` | 删除；`delete` 空条件直接拒绝 |
| `batchInsert(list)` | 单语句分批插入，自动开启事务，任一失败整体回滚 |

### 条件与排序

条件用方法引用表达列，参数经类型处理器绑定，避免手写列名与注入：

```java
Condition<PlayerBackpack> condition = Condition.where(PlayerBackpack.class)
        .eq(PlayerBackpack::getOwner, uuid)
        .ge(PlayerBackpack::getLevel, 2)
        .or(Condition.where(PlayerBackpack.class).isNull(PlayerBackpack::getName));

List<PlayerBackpack> rows = session.selectList(PlayerBackpack.class, condition,
        Sort.desc(PlayerBackpack.class, PlayerBackpack::getLevel).thenAsc(PlayerBackpack::getId));
```

支持 `eq / ne / gt / ge / lt / le / like / isNull / isNotNull / between / in / notIn / and / or / raw`。空条件、空 `notIn` 会被拒绝（避免退化成恒真导致全表删除）。`Sort` 支持 `asc` / `desc` 与 `thenAsc` / `thenDesc`。

### 事务

`TransactionTemplate.execute/run` 按线程绑定一个 `SqlSession` 与连接：正常返回提交，抛异常回滚；嵌套调用复用外层事务、仅创建 savepoint，内层失败只回滚到该 savepoint。也可在非自动提交会话上手动 `session.commit()` / `rollback()`。乐观锁的版本回写会在事务提交成功后才落到实体。

## ORM 乐观锁（`@Version`）

`com.floyd.core.database.orm` 提供 PO ↔ 表映射（`SqlSession` / `TransactionTemplate`）。并发写入用 `@Version` 做乐观锁：

```java
@Table("player_backpack")
public class PlayerBackpack {
    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;
    @Version
    private long version;      // 首行由调用方写 1
}
```

契约：

| 行为 | 说明 |
| --- | --- |
| `updateById` / `updateSelective` | 生成 `SET ..., version = version + 1 WHERE pk = ? AND version = ?`，期望版本取自实体当前值（事务内已 bump 过则取待提交值） |
| 返回 1 | 写入成功，**实体内存版本 +1**：自动提交时立即生效；事务内延迟到提交成功后才写回实体，回滚则丢弃，避免内存版本与库脱节。可直接再保存 |
| 返回 0 | 版本已被别人改过，或行已不存在；不抛异常，由调用方决定是重读还是放弃 |
| `upsert` | 对带 `@Version` 的实体抛 `OrmException`：按主键覆盖会绕过乐观锁，请用 `updateById` |
| `insert` / `batchInsert` / `delete` | 不参与乐观锁；插入时版本值由调用方给定（通常 1）。`insert` / `insertIgnore` / `batchInsert` 前若包装类型版本为 `null` 会 fail-fast 抛 `OrmException`（否则会写入 `NULL`，之后 `AND version = NULL` 永不匹配） |
| 类型 | `@Version` 字段只能是 `long` / `Long` / `int` / `Integer`，且不能与 `@Id` 同字段；递增溢出（`int` 到上限、`long` 到 `Long.MAX_VALUE`）会抛 `OrmException` |

::: warning 事务与嵌套 savepoint
版本 bump 以事务为单位延迟：提交成功后写回实体，回滚则丢弃。若外层事务内用 `TransactionTemplate` 的嵌套块（savepoint）更新同一实例后又回滚该块，框架收不到 savepoint 回滚通知，内存版本可能偏大；出现该场景请重新 `selectById` 加载实体。
:::

典型用法（同一玩家被两个服同时写，只有先提交者胜出）：

```java
transactions.run(session -> {
    int affected = session.updateById(meta);
    if (affected == 0) {
        boolean exists = session.selectById(PlayerBackpack.class, uuid) != null;
        if (exists) throw new StaleWriteException();   // 版本冲突 → 整事务回滚
        session.insert(meta);                          // 首次落库
    }
    // ... 同一事务内更新从表
});
```

## 数据库自动装配（`@EnableDatabase`）

在插件主类上标注 `@EnableDatabase`，框架就会创建连接池并装配整套 ORM；不标注则完全不碰数据库（不建连接池、ORM 休眠），只用框架不用数据库的插件零负担。

```java
@EnableDatabase
public class MyPlugin extends FloydPlugin { ... }
```

`FloydPlugin` 检测到该注解后会注册 `FloydDatabaseConfiguration`，它读取框架自带的 `database.*` 配置创建 `DatabaseManager`，并直接声明 `TypeHandlerRegistry`、`EntityMetaRegistry`、`SqlDialect`、`SqlSessionFactory`、`TransactionTemplate` 这几个 ORM Bean —— 全部集中在这一个配置类里。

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

可调项：定义一个 `OrmOptions` Bean（`workerId` / `datacenterId` / `batchSize`）覆盖雪花节点与批大小，不定义则用 `OrmOptions.defaults()`（1/1/500）。覆盖任一装配项用**同名 Bean** 声明即可。

实现细节：`FloydDatabaseConfiguration` 有意不加 `@Configuration`（它位于被所有插件扫描的 `com.floyd.core` 下，加了注解会导致未启用的插件也建连接池），而由 `FloydPlugin` 在检测到 `@EnableDatabase` 时显式注册为 lite 配置；由于「被注册」本身就等价于「数据库已启用」，ORM Bean 直接作为它的 `@Bean` 声明即可，无需额外的条件判断或 `BeanDefinitionRegistryPostProcessor`。`DatabaseSettings` 同样由它声明为 Bean（不是 `@Component`），未启用的插件不会生成 `database.*` 配置项。
