# ORM Mapping and CRUD

> The SQL builders commit each statement on its own and do not span statements. Use this page's ORM when you need PO ↔ table mapping, lambda conditions or transactions.

`com.floyd.core.database.orm` is a lightweight ORM on top of the SQL builders. The entry point is `SqlSessionFactory` (`@EnableDatabase` wires one for you; for connections and settings see [Connection and Configuration](/en/modules/database/connection)):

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

A `SqlSession` is not thread safe and must be closed; prefer going through `TransactionTemplate`. The `SqlSessionFactory(provider, workerId, datacenterId)` overload chooses the snowflake node; the batch size defaults to 500 and can be overridden with the five argument constructor or `OrmOptions` (`OrmOptions` can also replace the `ASSIGN_ID` generator globally via `idGenerator`).

## Entity mapping

Every annotation and attribute is documented in [Annotation Configuration](/en/modules/database/annotations); the example below shows them together:

```java
// required, schema.table is allowed
@Table("player_backpack")
public class PlayerBackpack {

    // required, exactly one
    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;

    // optional: when the column differs by convention
    @Column("display_name")
    private String name;

    // a derived field that is not persisted
    @Column(ignore = true)
    private int cachedTotal;

    // enum storage, NAME by default
    @Enumerated(EnumType.ORDINAL)
    private Switch state;

    // built-in type handler
    private Instant createdAt;
}
```

- Fields without `@Column` map through `SnakeCaseNamingStrategy` (`createdAt` → `created_at`).
- `static` / `transient` / `@Column(ignore = true)` fields are skipped; a database generated key is never part of `INSERT`.
- The class must be concrete; a missing `@Table`/`@Id`, a duplicate column, or more than one `@Id`/`@Version` throws `EntityMappingException` when the metadata is first built.
- `@Column(insertable = false)` / `updatable = false` keep a column out of `INSERT` / `UPDATE`.
- `@Convert(MyConverter.class)` uses a `ValueConverter` to store arbitrary types (for example `List<ItemStack>` as JSON); the converter needs a public no-arg constructor.

## Primary key strategies (`IdStrategy`)

| Strategy | Detail |
| --- | --- |
| `AUTO` | Database generated; a `Long` / `Integer` field, read back after the insert |
| `INPUT` | Assigned by the caller, nothing generated |
| `UUID` | A random `UUID` is assigned when the field is `null` |
| `ASSIGN_ID` | Assigns an id when the field is `null`: the built-in snowflake generator produces a `Long` by default; can be customised globally via `OrmOptions#idGenerator` |

An `AUTO` entity cannot use `upsert` (it needs an assigned key).

`ASSIGN_ID` uses the built-in `SnowflakeIdGenerator` by default (its node comes from `OrmOptions`'s `workerId` / `datacenterId`). Set `idGenerator` on the `OrmOptions` bean to supply a custom `IdGenerator<Long>` that applies globally to every `ASSIGN_ID` entity of the plugin.

### Custom ID generator example

The `OrmOptions` bean below replaces the `ASSIGN_ID` generator with a custom `IdGenerator<Long>` that applies globally to every `ASSIGN_ID` entity of the plugin:

```java
@Bean
OrmOptions ormOptions() {
    AtomicLong sequence = new AtomicLong(1000L);
    IdGenerator<Long> idGenerator = sequence::incrementAndGet;
    return new OrmOptions(1L, 1L, 500, idGenerator);
}
```

You can also pass your own `IdGenerator<Long>` implementation; whatever `nextId()` returns is written to the entity primary key (the field type must be `Long` / `long`).

## Built-in field types

`TypeHandlerRegistry` registers `String`, `Integer`, `Long`, `Double`, `Float`, `Boolean`, `BigDecimal`, `UUID`, `byte[]`, `Instant`, `LocalDateTime`, `LocalDate`, `java.util.Date` and enums (`@Enumerated`). Primitives are boxed automatically; use `@Convert` or register a custom `TypeHandler` for anything else.

`java.util.Date` is mapped as a JDBC `TIMESTAMP` (millisecond precision): writes and condition parameters are converted to `java.sql.Timestamp`, and reads accept the `Timestamp` / `java.sql.Date` / `LocalDateTime` / `Instant` / numeric / string shapes drivers return. The support is meant for legacy entities; prefer `Instant` / `LocalDateTime` / `LocalDate` in new entities.

## CRUD (`SqlSession`)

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

## Raw SQL

When you need to bypass entity mapping, `SqlSession` can execute SQL directly (still on the same connection and transaction):

| Method | Description |
| --- | --- |
| `execute(String sql, Object... params)` | Runs INSERT / UPDATE / DELETE / DDL and returns the affected row count; DDL or a driver that reports no update count returns `0` |
| `query(String sql, RowMapper<T> rowMapper, Object... params)` | Runs a query and maps each row through a `RowMapper` |
| `queryForList(String sql, Object... params)` | Runs a query and returns `List<Map<String, Object>>` keyed by column label in column order |

```java
int affected = session.execute(
        "UPDATE player_backpack SET level = ? WHERE owner = ?", 5, uuid);

List<Map<String, Object>> rows = session.queryForList(
        "SELECT id, level FROM player_backpack WHERE level >= ?", 2);

List<String> names = session.query(
        "SELECT name FROM player_backpack ORDER BY id", rs -> rs.getString(1));
```

Parameters use `?` placeholders bound positionally through `setObject`, bypassing the ORM `TypeHandlerRegistry`: pass only types the JDBC driver natively understands, and convert complex types such as `java.util.Date`, `Instant`, `LocalDateTime`, enums or custom objects first. The SQL runs unchanged and is not protected by `Condition`'s guards against unbounded deletes.

## Conditions and sorting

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

## Transactions

`TransactionTemplate.execute/run` binds one `SqlSession` and connection to the thread: commit on normal return, rollback on a throwable. A nested call reuses the outer transaction and only creates a savepoint, so a failing inner block rolls back to that savepoint. You can also call `session.commit()` / `rollback()` on a non auto commit session. The optimistic-lock version write-back reaches the entity only after the transaction commits.

## ORM optimistic locking (`@Version`)

Concurrent writes use `@Version`:

```java
@Table("player_backpack")
public class PlayerBackpack {

    @Id(strategy = IdStrategy.INPUT)
    private String playerUuid;

    // the caller writes 1 on the first row
    @Version
    private long version;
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
