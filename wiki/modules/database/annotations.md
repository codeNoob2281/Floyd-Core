# 注解配置

## 概述

`com.floyd.core.database.orm.annotation` 下的注解用于声明实体类（PO）与数据库表的映射关系。实体元数据在首次使用时构建并缓存，映射错误（缺少必填注解、列名冲突、字段类型与策略不匹配等）会在此时抛出 `EntityMappingException`。

| 注解 | 目标 | 必填 | 作用 |
| --- | --- | --- | --- |
| `@Table` | `TYPE` | 是 | 标记可持久化实体并声明表名 |
| `@Id` | `FIELD` | 是（恰好一个） | 标记主键字段并选择主键策略 |
| `@Column` | `FIELD` | 否 | 自定义列名、忽略字段、控制是否参与 `INSERT` / `UPDATE` |
| `@Version` | `FIELD` | 否（至多一个） | 标记乐观锁版本列 |
| `@Enumerated` | `FIELD` | 否 | 声明枚举字段的存储方式（默认 `NAME`） |
| `@Convert` | `FIELD` | 否 | 用 `ValueConverter` 转换自定义类型 |
| `@EnableDatabase` | `TYPE` | 否 | 在插件主类上启用数据库自动装配 |

实体示例：

```java
@Table("player_backpack")
public class PlayerBackpack {

    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;

    @Column("display_name")
    private String name;

    @Column(ignore = true)
    private int cachedTotal;

    @Enumerated(EnumType.ORDINAL)
    private Switch state;

    @Version
    private long version;
}
```

映射规则：

- 未标注 `@Column` 的字段按 `SnakeCaseNamingStrategy` 推导列名（`createdAt` → `created_at`）。
- `static`、`transient`、synthetic 字段与 `@Column(ignore = true)` 字段不参与映射；父类声明的字段同样参与映射。
- 实体类必须是具体类（非接口、抽象类、枚举、数组或基本类型），并声明无参构造器（可以是 `private`）。
- 字段类型需有对应的 `TypeHandler`（内置类型见 [ORM 映射与读写](/modules/database/orm)），否则在构建元数据时抛 `EntityMappingException`。

## @Table

标记一个类为可持久化实体并声明其表名。每个实体都必须标注 `@Table`。

```java
@Table("player_backpack")
public class PlayerBackpack { ... }

@Table("game.player_backpack") // 带 schema
public class GameBackpack { ... }
```

### value

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `String` | 是 | 无 |

表名。允许 `schema.table` 形式，方言会为每一段分别加引号（如 `"game"."player_backpack"`）。值不能为空或空白，否则构建元数据时抛 `EntityMappingException`；类上缺少 `@Table` 同样报错。

- 目标：`TYPE`

## @Id

标记主键字段。每个实体必须有且只有一个 `@Id`，缺失或出现多个时抛 `EntityMappingException`。主键列不会出现在 `UPDATE ... SET` 中。

### strategy

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `IdStrategy` | 否 | `AUTO` |

主键生成策略，取值：

| 取值 | 字段类型 | 行为 |
| --- | --- | --- |
| `AUTO` | `Long` / `long` / `Integer` / `int` | 数据库自增；主键列不参与 `INSERT`，插入后回读生成的键并写回实体。带自增主键的实体不能使用 `upsert`（抛 `OrmException`） |
| `INPUT` | 任意类型 | 由调用方赋值，框架不生成；插入时主键为 `null` 抛 `OrmException` |
| `UUID` | `UUID` | 字段为 `null` 时生成随机 `UUID` 并写回实体；已有值保持不变 |
| `ASSIGN_ID` | `Long` / `long` | 字段为 `null` 时分配 id 并写回实体；默认由内置雪花 `SnowflakeIdGenerator` 生成，节点由 `OrmOptions` 的 `workerId` / `datacenterId` 决定，可用 `OrmOptions#idGenerator` 全局替换生成器 |

字段类型与策略不匹配（如 `UUID` 策略配 `String` 字段、`ASSIGN_ID` 配 `Integer` 字段）时，在构建元数据时抛 `EntityMappingException`。

```java
@Id(strategy = IdStrategy.ASSIGN_ID)
private Long id;
```

- 目标：`FIELD`

## @Column

自定义字段与列的映射。字段不标注 `@Column` 时按蛇形命名策略映射列名，因此只有列名与约定不同或需要控制持久化行为时才需要该注解。

### value

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `String` | 否 | `""` |

列名。留空表示按命名策略从字段名推导。多个字段（含父类字段）映射到同一列名时抛 `EntityMappingException`。

```java
@Column("display_name")
private String name;
```

### ignore

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `boolean` | 否 | `false` |

为 `true` 时该字段完全不参与持久化：既不读取也不写入，等价于 `static` / `transient` 字段。适用于派生状态、缓存等。

```java
@Column(ignore = true)
private int cachedTotal;
```

### insertable

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `boolean` | 否 | `true` |

为 `false` 时该列不参与 `INSERT`（包括 `insert`、`insertIgnore`、`batchInsert` 以及 `upsert` 的插入部分）。数据库生成的主键（`IdStrategy.AUTO`）无论该属性如何都不参与 `INSERT`。

### updatable

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `boolean` | 否 | `true` |

为 `false` 时该列不参与 `UPDATE ... SET`（包括 `updateById`、`updateSelective` 以及 `upsert` 的更新部分）。主键列与 `@Version` 列由框架单独处理，不受该属性影响。

- 目标：`FIELD`

## @Version

标记乐观锁版本列，无参数。

- 目标：`FIELD`；每个实体至多一个 `@Version`，且不能与 `@Id` 标在同一字段上，否则抛 `EntityMappingException`。
- 字段类型只能是 `long` / `Long` / `int` / `Integer`，其他类型抛 `EntityMappingException`。
- `updateById` / `updateSelective` 生成 `SET ..., version = version + 1 WHERE pk = ? AND version = ?`，期望版本取自实体当前值（事务内已递增过则取待提交值）；影响行数为 `0` 表示版本冲突或行不存在，不抛异常，由调用方决定重读或放弃。
- 写入成功（影响 1 行）后，内存中的版本 +1：自动提交时立即生效，事务内延迟到提交成功后才写回实体，回滚则丢弃。
- 初始版本由调用方写入（通常为 `1`）。`insert` / `insertIgnore` / `batchInsert` 时若包装类型（`Long` / `Integer`）版本为 `null` 会立即抛 `OrmException`，避免写入 `NULL` 后条件永不匹配；更新时版本为 `null` 同样抛 `OrmException`。
- 带 `@Version` 的实体不能使用 `upsert`（会绕过乐观锁，抛 `OrmException`）。
- 版本递增溢出（`int` 到上限、`long` 到 `Long.MAX_VALUE`）时抛 `OrmException`。

```java
@Table("player_backpack")
public class PlayerBackpack {

    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;

    @Version
    private long version; // 首行由调用方写 1
}
```

更完整的契约与示例见 [ORM 映射与读写](/modules/database/orm)。

## @Enumerated

声明枚举字段的存储方式。仅可用于枚举类型字段；标注在非枚举字段上会抛 `EntityMappingException`。枚举字段即使不标注该注解也会按默认的 `NAME` 存储。

### value

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `EnumType` | 否 | `EnumType.NAME` |

| 取值 | 存储 | 说明 |
| --- | --- | --- |
| `NAME` | 字符串（`VARCHAR`） | 存 `Enum#name()`；读取时用 `Enum.valueOf` 还原 |
| `ORDINAL` | 整数（`INTEGER`） | 存 `Enum#ordinal()`；读取时按序号还原，序号越界抛 `SQLException`（经会话包装为 `OrmException`） |

`ORDINAL` 依赖枚举常量的声明顺序，调整顺序会导致旧数据错位，通常建议使用 `NAME`。枚举字段为 `null` 时写入 SQL `NULL`，读取得到 `null`。

```java
@Enumerated(EnumType.ORDINAL)
private Switch state;
```

- 目标：`FIELD`

## @Convert

用 `ValueConverter` 在入库前把字段值转换成列值、读取时转回，用于 ORM 内置类型不支持的类型（如把 `List<ItemStack>` 存成 JSON）。`@Convert` 优先于内置类型处理器与 `@Enumerated`。

### value

| 类型 | 必填 | 默认 |
| --- | --- | --- |
| `Class<? extends ValueConverter<?, ?>>` | 是 | 无 |

转换器实现类：

- 必须声明无参构造器（框架在构建元数据时通过反射实例化一次并缓存）。
- 实现 `ValueConverter<A, B>`：`A` 为字段类型，`B` 为入库的列类型；`B` 必须已有对应的 `TypeHandler`（如 `String`、`byte[]`），否则构建元数据时抛 `EntityMappingException`。
- 字段值为 `null` 时不会调用转换器，直接按列类型写入 SQL `NULL`；读取到 `NULL` 时直接返回 `null`。

```java
public class ItemListConverter implements ValueConverter<List<ItemStack>, String> {

    @Override
    public String toDatabase(List<ItemStack> attribute) {
        return ItemCodec.encode(attribute);
    }

    @Override
    public List<ItemStack> fromDatabase(String column) {
        return ItemCodec.decode(column);
    }
}

@Table("player_backpack")
public class PlayerBackpack {

    @Convert(ItemListConverter.class)
    private List<ItemStack> items;
}
```

- 目标：`FIELD`

## @EnableDatabase

在插件主类上标注以启用数据库支持，无参数。

- 目标：`TYPE`，可继承（`@Inherited`）。
- 标注后 `FloydPlugin` 会注册 `DatabaseConfiguration`，按 `database.*` 配置创建 `DatabaseManager` 并装配 `TypeHandlerRegistry`、`EntityMetaRegistry`、`SqlDialect`、`SqlSessionFactory`、`TransactionTemplate` 等 Bean；不标注则不创建连接池，ORM 保持休眠。
- 详见 [连接与配置](/modules/database/connection)。

```java
@EnableDatabase
public class MyPlugin extends FloydPlugin { ... }
```
