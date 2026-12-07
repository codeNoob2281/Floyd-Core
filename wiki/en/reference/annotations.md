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
