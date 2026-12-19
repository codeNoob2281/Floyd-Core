# Annotations

## Framework Annotations

### @SubCommandHandler

Marks a class as a command handler and declares its root command.

```java
@SubCommandHandler(rootCommand = "backpack")
public class BackpackSubCmdHandler { }
```

| Attribute | Type | Required | Description |
| --- | --- | --- | --- |
| `rootCommand` | `String` | yes | Root command name; must be declared in `plugin.yml` under `commands` |

- Target: `TYPE`, inherited (`@Inherited`)
- Meta-annotated with `@Component` (becomes a Spring bean automatically)
- Classes sharing a `rootCommand` are merged; path conflicts fail at startup

### @SubCommandMapping

Maps a method to a sub-command path.

```java
@SubCommandMapping(commands = {"clear", "confirm"}, permission = "myplugin.clear")
public boolean onConfirm(CommandSender sender) { ... }
```

| Attribute | Type | Default | Description |
| --- | --- | --- | --- |
| `commands` | `String[]` | `{}` | Sub-command path; empty means the root command itself |
| `permission` | `String` | `""` | Required permission; empty means no check |
| `isFallback` | `boolean` | `false` | Fallback handler when nothing matches |

- Target: `METHOD`
- Return: `void` / `boolean` / `SubCommandInvokeResult`
- Only one `isFallback = true` method per root command

### @SubCommandParam

Binds the Nth argument to a method parameter or a POJO field.

```java
@SubCommandParam(index = 0, description = "target player",
        completer = ParameterCompleterFactory.ONLINE_PLAYERS) Player target
```

| Attribute | Type | Default | Description |
| --- | --- | --- | --- |
| `index` | `int` | required | 0-based index, counted after the sub-command path |
| `description` | `String` | `""` | Parameter name in error messages |
| `required` | `boolean` | `true` | Whether a missing value is an error |
| `defaultValue` | `String` | `""` | Default for optional parameters (converted afterwards) |
| `completer` | `String` | `""` | Completer bean name |

- Target: `PARAMETER`, `FIELD`

### @SubCommandBody

Binds several arguments to one POJO whose fields carry `@SubCommandParam`.

```java
@SubCommandMapping(commands = "admin")
public void admin(CommandSender sender, @SubCommandBody AdminBody body) { }
```

- Target: `PARAMETER`
- The POJO needs a no-arg constructor; fields may be `private`

### @RequiredPermission

Method-level permission check enforced by `PermissionAspect` through AOP.

```java
@RequiredPermission(value = "floydbackpack.clear", message = "§cNo permission", tipPermValue = true)
public void clear(Player player) { }
```

| Attribute | Type | Default | Description |
| --- | --- | --- | --- |
| `value` | `String` | required | Permission node; empty throws `PluginBizException` |
| `message` | `String` | `"you don't have permission to execute this command."` | Failure message |
| `tipPermValue` | `boolean` | `false` | Whether to include the node in the message |

- Target: `METHOD`
- The method must have a `Player` parameter
- Console senders bypass the check

## ORM Annotations

For the `com.floyd.core.database.orm` PO ↔ table mapping, see [Database · Annotation Configuration](/en/modules/database/annotations) for the full description of every attribute.

### @Table

Marks a persistable entity and declares its table.

| Attribute | Type | Required | Notes |
| --- | --- | --- | --- |
| `value` | `String` | Yes | Table name; `schema.table` is allowed (each part quoted separately) |

- Target: `TYPE`

### @Id

Marks the primary key field; exactly one per entity.

| Attribute | Type | Default | Notes |
| --- | --- | --- | --- |
| `strategy` | `IdStrategy` | `AUTO` | Key generation strategy |

- `IdStrategy`: `AUTO` (database generated) / `INPUT` (caller assigned) / `UUID` / `ASSIGN_ID`
- Target: `FIELD`

### @Column

Customizes the column a field maps to.

| Attribute | Type | Default | Notes |
| --- | --- | --- | --- |
| `value` | `String` | `""` | Column name; empty = snake case naming strategy |
| `ignore` | `boolean` | `false` | Do not persist this field |
| `insertable` | `boolean` | `true` | Include in `INSERT` |
| `updatable` | `boolean` | `true` | Include in `UPDATE` |

- Target: `FIELD`

### @Version

Marks the optimistic locking column; an `UPDATE` appends `AND version = ?` and bumps the column.

- The field must be `long` / `Long` / `int` / `Integer` and must not be the `@Id` field; the caller writes the initial value (usually 1)
- `upsert` is rejected for a `@Version` entity
- Target: `FIELD`

### @Enumerated

Declares how an enum field is stored.

| Attribute | Type | Default | Notes |
| --- | --- | --- | --- |
| `value` | `EnumType` | `NAME` | `NAME` (stores `name()`) or `ORDINAL` |

- Target: `FIELD`

### @Convert

Uses a `ValueConverter` to convert a field before binding and back when reading.

| Attribute | Type | Required | Notes |
| --- | --- | --- | --- |
| `value` | `Class<? extends ValueConverter<?, ?>>` | Yes | Converter class with a public no-arg constructor |

- Target: `FIELD`

## Spring Annotations Used Alongside

| Annotation | Purpose |
| --- | --- |
| `@Component` / `@Service` | Make the class a bean (required for handlers, settings, messages, completers) |
| `@ComponentScan(basePackages = {...})` | Scan both the plugin package and `com.floyd.core` |
| `@Configuration` + `@Bean` | Wire objects that cannot be auto-constructed |
| `@Autowired` + `@Lazy` | Field injection and cycle breaking |
| `@Order` | Adjust `TypeConvertProvider` registration order |

## Validation Timing

| Check | Timing |
| --- | --- |
| Empty root command | Startup |
| Unsupported parameter type | Startup (`ParameterResolver`) |
| Duplicate path | Startup (merging mappings) |
| Multiple fallbacks | Startup |
| Insufficient permission | Runtime (before dispatch / aspect) |
| Missing parameter, conversion failure | Runtime (red message, method not invoked) |
