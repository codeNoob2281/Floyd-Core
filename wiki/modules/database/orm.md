# ORM 映射与读写

> SQL 构建器每条语句自主提交、不支持跨语句事务。需要 PO ↔ 表映射、条件查询或事务时，使用本页的 ORM。

`com.floyd.core.database.orm` 在 SQL 构建器之上提供一层轻量 ORM。入口是 `SqlSessionFactory`（`@EnableDatabase` 会自动装配一个；数据库连接与配置见 [连接与配置](/modules/database/connection)）：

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

`SqlSession` 非线程安全，必须用完即关，优先通过 `TransactionTemplate` 使用。另一个构造器 `SqlSessionFactory(provider, workerId, datacenterId)` 用于指定雪花节点；批大小默认 500，可用 5 参构造器或 `OrmOptions` 覆盖（`OrmOptions` 还可用 `idGenerator` 全局替换 `ASSIGN_ID` 的生成器）。

## 实体映射

各注解与属性的完整说明见 [注解配置](/modules/database/annotations)，下面是一个综合示例：

```java
// 必填，允许 schema.table
@Table("player_backpack")
public class PlayerBackpack {

    // 必填且恰好一个
    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;

    // 可选：列名与约定不同时
    @Column("display_name")
    private String name;

    // 不持久化的派生字段
    @Column(ignore = true)
    private int cachedTotal;

    // 枚举存储方式，默认 NAME
    @Enumerated(EnumType.ORDINAL)
    private Switch state;

    // 内置类型处理器
    private Instant createdAt;
}
```

- 无 `@Column` 的字段按 `SnakeCaseNamingStrategy` 映射列名（`createdAt` → `created_at`）。
- `static` / `transient` / `@Column(ignore = true)` 字段不参与映射；数据库生成的主键自动不参与 `INSERT`。
- 类必须是具体类；缺 `@Table`/`@Id`、列名冲突、多个 `@Id` 或 `@Version` 等在首次构建元数据时抛 `EntityMappingException`。
- `@Column(insertable = false)` / `updatable = false` 可让某列不参与 `INSERT` / `UPDATE`。
- `@Convert(MyConverter.class)` 用 `ValueConverter` 把任意类型转成可入库的值（如 `List<ItemStack>` 存 JSON），转换器需公共无参构造器。

## 主键策略（`IdStrategy`）

| 策略 | 说明 |
| --- | --- |
| `AUTO` | 数据库自增；字段为 `Long` / `Integer`，插入后回读 |
| `INPUT` | 调用方赋值，不生成 |
| `UUID` | 字段为 `null` 时生成随机 `UUID` |
| `ASSIGN_ID` | 字段为 `null` 时分配 id：默认由内置雪花生成器生成 `Long`，可经 `OrmOptions#idGenerator` 全局自定义 |

`AUTO` 主键的实体不能用 `upsert`（需要已赋值的键）。

`ASSIGN_ID` 默认使用内置的 `SnowflakeIdGenerator`（节点由 `OrmOptions` 的 `workerId` / `datacenterId` 决定）；在 `OrmOptions` Bean 上设置 `idGenerator` 可传入自定义的 `IdGenerator<Long>`，对该插件所有 `ASSIGN_ID` 实体全局生效。

### 自定义 id 生成器使用示例

下面的 `OrmOptions` Bean 把 `ASSIGN_ID` 的生成器换成自定义的 `IdGenerator<Long>`，对插件里所有 `ASSIGN_ID` 实体全局生效：

```java
@Bean
OrmOptions ormOptions() {
    AtomicLong sequence = new AtomicLong(1000L);
    IdGenerator<Long> idGenerator = sequence::incrementAndGet;
    return new OrmOptions(1L, 1L, 500, idGenerator);
}
```

也可以传入自己实现的 `IdGenerator<Long>` 类；`nextId()` 的返回值会写进实体主键（字段类型需为 `Long` / `long`）。

## 内置字段类型

`TypeHandlerRegistry` 默认注册：`String`、`Integer`、`Long`、`Double`、`Float`、`Boolean`、`BigDecimal`、`UUID`、`byte[]`、`Instant`、`LocalDateTime`、`LocalDate`、`java.util.Date`，以及枚举（`@Enumerated`）。基本类型自动装箱匹配；其他类型用 `@Convert` 或注册自定义 `TypeHandler`。

`java.util.Date` 按 JDBC `TIMESTAMP`（毫秒精度）映射：写入与条件参数都转成 `java.sql.Timestamp`，读取兼容驱动返回的 `Timestamp` / `java.sql.Date` / `LocalDateTime` / `Instant` / 数字 / 字符串。该支持用于兼容遗留实体，新实体优先使用 `Instant` / `LocalDateTime` / `LocalDate`。

## CRUD（`SqlSession`）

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

## 直接执行 SQL

需要绕过实体映射时，`SqlSession` 可以直接执行 SQL（仍走同一个连接与事务）：

| 方法 | 说明 |
| --- | --- |
| `execute(String sql, Object... params)` | 执行 INSERT / UPDATE / DELETE / DDL，返回受影响行数；DDL 或驱动不报告更新计数时返回 `0` |
| `query(String sql, RowMapper<T> rowMapper, Object... params)` | 查询，并用 `RowMapper` 逐行映射 |
| `queryForList(String sql, Object... params)` | 查询，返回 `List<Map<String, Object>>`（键为列标签，按列序） |

```java
int affected = session.execute(
        "UPDATE player_backpack SET level = ? WHERE owner = ?", 5, uuid);

List<Map<String, Object>> rows = session.queryForList(
        "SELECT id, level FROM player_backpack WHERE level >= ?", 2);

List<String> names = session.query(
        "SELECT name FROM player_backpack ORDER BY id", rs -> rs.getString(1));
```

参数用 `?` 占位并按位置 `setObject` 绑定，绕过 ORM 的 `TypeHandlerRegistry`：只应传入 JDBC 驱动原生支持的类型，`java.util.Date`、`Instant`、`LocalDateTime`、枚举、自定义对象等复杂类型需由调用方先行转换。SQL 原样执行，不经过 `Condition` 的防全表删等保护。

## 条件与排序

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

## 事务

`TransactionTemplate.execute/run` 按线程绑定一个 `SqlSession` 与连接：正常返回提交，抛异常回滚；嵌套调用复用外层事务、仅创建 savepoint，内层失败只回滚到该 savepoint。也可在非自动提交会话上手动 `session.commit()` / `rollback()`。乐观锁的版本回写会在事务提交成功后才落到实体。

## ORM 乐观锁（`@Version`）

并发写入用 `@Version` 做乐观锁：

```java
@Table("player_backpack")
public class PlayerBackpack {

    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;

    // 首行由调用方写 1
    @Version
    private long version;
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
        if (exists) {
            throw new StaleWriteException(); // 版本冲突 → 整事务回滚
        }
        session.insert(meta); // 首次落库
    }
    // ... 同一事务内更新从表
});
```
