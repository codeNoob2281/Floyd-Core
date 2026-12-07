# Command System

The command module is the heaviest part of the framework: describe a command tree with annotations and let the framework handle registration, dispatch, permission checks, parameter binding and tab completion.

## How It Works

```
Plugin startup
   │
   ├─ CommandDispatcher (BeanPostProcessor)
   │     collects every bean and asks each CommandHandlerAdapter whether it supports it
   │
   ├─ SubCommandHandlerAdapter
   │     parses the @SubCommandHandler root command and all @SubCommandMapping methods
   │
   ├─ Merge: mappings sharing a root command are merged (MergeableCommandHandlerMapping)
   │
   └─ SmartInitializingSingleton#afterSingletonsInstantiated
         Bukkit.getPluginCommand(root).setExecutor(new SubCommandExecutor(mapping))
```

At runtime:

```
/myplugin admin kick Steve
    │
    ├─ prefix match: admin → admin kick (longest match wins)
    ├─ remaining args: [Steve] handed to the method
    ├─ permission: @SubCommandMapping.permission
    └─ parameter binding → reflective invocation
```

## Declaring the Root Command

```java
@SubCommandHandler(rootCommand = "myplugin")
public class MyCommandHandler {
    // ...
}
```

`@SubCommandHandler` is meta-annotated with `@Component`, so it becomes a bean as soon as it is inside the scanned packages.

::: warning The root command must exist in plugin.yml
The dispatcher calls `Bukkit.getPluginCommand(rootCommand)`; an undeclared command yields `null` and a `NullPointerException`. Sub-commands do **not** need their own entries.
:::

```yaml
commands:
  myplugin:
    description: Demo command
    aliases: [ mp ]
```

## Mapping Methods

```java
@SubCommandMapping(commands = "reload", permission = "myplugin.reload")
public void reload(CommandSender sender) { /* ... */ }
```

| Attribute | Type | Default | Description |
| --- | --- | --- | --- |
| `commands` | `String[]` | `{}` | Sub-command path, one element per segment; empty means the root command itself |
| `permission` | `String` | `""` | Required permission; empty means no check |
| `isFallback` | `boolean` | `false` | Whether this is the fallback handler invoked when nothing matches |

Each array element is one path segment:

```java
@SubCommandMapping(commands = {"clear", "confirm"})
public boolean onClearConfirm(CommandSender sender) { ... }
// handles /myplugin clear confirm
```

### The Root Command Itself

`commands = {}` (the default) maps "root command with no arguments":

```java
@SubCommandMapping
public void root(CommandSender sender) {
    sender.sendMessage("Use /myplugin help");
}
```

### Fallback Handler

```java
@SubCommandMapping(isFallback = true)
public void fallback(CommandSender sender, String[] args) {
    sender.sendMessage("Unknown sub command: " + String.join(" ", args));
}
```

- Invoked only when no sub-command matched;
- Only **one** fallback per root command — a second one throws `IllegalArgumentException` at startup;
- The fallback receives the full argument list (excluding the root command).

### Sharing a Root Command

Several classes can implement the same root command; the framework merges them:

```java
@SubCommandHandler(rootCommand = "backpack")
public class BackpackClearCmdHandler { /* clear, clear confirm, clear cancel */ }

@SubCommandHandler(rootCommand = "backpack")
public class BackpackUpgradeCmdHandler { /* upgrade, set-level */ }
```

::: danger Duplicate mapping keys fail at startup
If two classes declare the same path (for example both declare `clear`), the merge throws `IllegalArgumentException: Duplicate mapping key: clear`. This is intentional: conflicts should surface at startup, not randomly at runtime.
:::

## Matching Rules

`SubCommandHandlerMapping` matches segment by segment and prefers the **longest match**:

| Input | Matched mapping | Arguments passed |
| --- | --- | --- |
| `/myplugin` | `commands = {}` | `[]` |
| `/myplugin clear` | `clear` | `[]` |
| `/myplugin clear confirm` | `clear confirm` | `[]` |
| `/myplugin clear confirm extra` | `clear confirm` | `[extra]` |

In other words, everything after the sub-command path is passed through untouched and interpreted by the parameter binding.

## Return Values

| Return | Effect |
| --- | --- |
| `void` | Treated as handled (`commandValid = true`) |
| `boolean` | Used as `commandValid`; `false` makes Bukkit print the usage message |
| `SubCommandInvokeResult` | Uses its `commandValid` |

```java
@SubCommandMapping(commands = "clear", permission = "myplugin.clear")
public boolean clear(CommandSender sender) {
    if (!(sender instanceof Player player)) {
        return false;   // Bukkit prints the usage of /myplugin
    }
    // ...
    return true;
}
```

## Parameter Binding

Four parameter forms exist. `ParameterResolver` turns them into binding metadata at **startup**, so no annotation scanning happens per call.

| Form | Source |
| --- | --- |
| `CommandSender sender` | The command sender (player or console) |
| `String[] args` | Raw arguments after the sub-command path |
| `@SubCommandParam(...) T value` | Converted by position from the argument array |
| `@SubCommandBody MyPojo body` | Multiple arguments bound to one POJO |

::: danger Unannotated parameters fail at startup
Any parameter other than `CommandSender` and `String[]` without `@SubCommandParam` / `@SubCommandBody` throws at startup:

```
IllegalArgumentException: Unsupported parameter type at position 1: org.bukkit.entity.Player
```
:::

### @SubCommandParam

```java
@SubCommandMapping(commands = "set-level", permission = "myplugin.admin")
public void setLevel(CommandSender sender,
                     @SubCommandParam(index = 0, description = "target player",
                             completer = ParameterCompleterFactory.ONLINE_PLAYERS) Player target,
                     @SubCommandParam(index = 1, description = "level",
                             completer = NamedParameterCompleter.BACKPACK_LEVEL) Integer level) {
    // /myplugin set-level Steve 5
}
```

| Attribute | Default | Description |
| --- | --- | --- |
| `index` | required | 0-based index, **counted from the first argument after the sub-command path** |
| `description` | `""` | Parameter name used in error messages |
| `required` | `true` | Whether a missing value is an error |
| `defaultValue` | `""` | Value used when `required = false` and the argument is missing (a string, converted afterwards) |
| `completer` | `""` | **Bean name** of the completer |

With `required = false` and no default, primitives become `0` / `false` and objects become `null`.

### @SubCommandBody

For many parameters, bind them to a POJO whose fields carry `@SubCommandParam`:

```java
public class ClearBody {
    @SubCommandParam(index = 0, description = "target player")
    private Player target;

    @SubCommandParam(index = 1, description = "reason", required = false, defaultValue = "manual")
    private String reason;
}

@SubCommandMapping(commands = {"admin", "clear"}, permission = "myplugin.admin")
public void adminClear(CommandSender sender, @SubCommandBody ClearBody body) {
    // body.getTarget() / body.getReason()
}
```

The POJO needs a **no-arg constructor**; fields may be `private` (the framework calls `setAccessible(true)`).

### Type Conversion

`TypeConverter` tries every custom `TypeConvertProvider` first, then the default implementation:

| Target type | Accepted input |
| --- | --- |
| `String` | Returned as-is |
| `int` / `Integer` | `Integer.parseInt` |
| `long` / `Long` | `Long.parseLong` |
| `double` / `Double` | `Double.parseDouble` |
| `float` / `Float` | `Float.parseFloat` |
| `boolean` / `Boolean` | `true/false`, `yes/no`, `on/off`, `1/0` (case-insensitive) |
| Any `enum` | Constant name, case-insensitive |
| `UUID` | `UUID.fromString` |
| `Player` | `Bukkit.getPlayer(name)`, online only |

A failed conversion sends a red message and the method is never invoked:

```
Invalid value for level (index=1): 'abc' (Cannot convert 'abc' to Integer)
```

::: tip Offline players
`Player` conversion only resolves online players. For offline handling, bind a `UUID` or `String` and call `Bukkit.getOfflinePlayer(...)` yourself; `ParameterCompleterFactory.OFFLINE_PLAYERS` provides matching completion.
:::

## Tab Completion

Completion has two stages — sub-commands first, then parameters:

```java
public List<String> onTabComplete(...) {
    // 1. Sub-command tree (permission filtered)
    List<String> results = commandCompleter.nextArgs(player, command.getName(), args);
    if (results != null && !results.isEmpty()) {
        return results;
    }
    // 2. Parameter-level completion
    return methodHandler.completeParam(sender, argIdx, args[args.length - 1]);
}
```

Sub-command completion uses `TrieCommandCompleter`, which stores command strings of the form `root sub sub` together with their permission. Sub-commands the player cannot use **never appear** in the list.

### Built-in Completers

| Constant | Bean name | Behaviour |
| --- | --- | --- |
| `ParameterCompleterFactory.ONLINE_PLAYERS` | `OnlinePlayersParameterCompleter` | Online player names, prefix filtered |
| `ParameterCompleterFactory.OFFLINE_PLAYERS` | `OfflinePlayersParameterCompleter` | Offline player names |

### Custom Completers

Implement `ParameterCompleter` and register it under a bean name:

```java
@Component(NamedParameterCompleter.BACKPACK_LEVEL)   // "backpackLevelParamCompleter"
public class BackpackLevelParamCompleter implements ParameterCompleter {

    private final PluginSettingsManager settings;

    public BackpackLevelParamCompleter(PluginSettingsManager settings) {
        this.settings = settings;
    }

    @Override
    public List<String> complete(CommandSender sender, String partial) {
        int max = settings.getProperty(UpgradeSettings.MAX_LEVEL);
        return IntStream.rangeClosed(1, max)
                .mapToObj(String::valueOf)
                .filter(s -> s.startsWith(partial))
                .toList();
    }
}
```

Then reference the bean name in the annotation:

```java
@SubCommandParam(index = 1, completer = NamedParameterCompleter.BACKPACK_LEVEL) Integer level
```

::: warning A wrong completer name throws
`ParameterCompleterFactory.create(name)` calls `getBean(name)` directly and throws `IllegalArgumentException: No such parameter completer: xxx` when it is missing. Collapse names into constants, as `NamedParameterCompleter` does.
:::

## Command Permission vs Method Permission

| Approach | Location | Behaviour |
| --- | --- | --- |
| `@SubCommandMapping(permission = "...")` | Command mapping | Checked before dispatch, sends a red message, also filters tab completion |
| `@RequiredPermission("...")` | Any bean method | AOP interception, see [Permission System](/en/modules/permission) |

Prefer `@SubCommandMapping(permission)` inside commands: it also affects completion and never enters the method body on failure.

## Extension Point

`CommandDispatcher` collects adapters through `ObjectProvider<List<CommandHandlerAdapter>>`. Implement `CommandHandlerAdapter` and register it as a bean to support a different annotation style:

```java
public interface CommandHandlerAdapter {
    boolean support(Object handler);
    CommandHandlerMapping getCommandHandlerMapping(Object handler);
}
```

## Startup Validation Checklist

| Check | When | Exception |
| --- | --- | --- |
| Empty root command | Parsing the handler | `IllegalArgumentException: SubCommandHandler annotation value cannot be empty` |
| Root command absent from plugin.yml | Registering the executor | `NullPointerException` |
| Duplicate path | Merging mappings | `Duplicate mapping key: xxx` |
| Two fallbacks | Registering handlers | `Only one fallback handler is allowed` |
| Duplicate root command, not mergeable | Merging mappings | `Duplicate root command: xxx` |
| Unannotated / unsupported parameter | Resolving method parameters | `Unsupported parameter type at position N` |

Surfacing all of this at startup is deliberate — a live server should never see a command silently stop working.

## Complete Example

```java
@SubCommandHandler(rootCommand = "shop")
public class ShopCmdHandler {

    private final ShopService shopService;

    public ShopCmdHandler(ShopService shopService) {
        this.shopService = shopService;
    }

    @SubCommandMapping
    public void root(CommandSender sender) {
        sender.sendMessage("Usage: /shop list | /shop buy <item> <amount>");
    }

    @SubCommandMapping(commands = "list")
    public void list(CommandSender sender) {
        shopService.listItems().forEach(sender::sendMessage);
    }

    @SubCommandMapping(commands = "buy", permission = "shop.buy")
    public boolean buy(CommandSender sender,
                       @SubCommandParam(index = 0, description = "item") String item,
                       @SubCommandParam(index = 1, description = "amount", required = false,
                               defaultValue = "1") int amount) {
        return shopService.buy(sender, item, amount);
    }

    @SubCommandMapping(isFallback = true)
    public void fallback(CommandSender sender, String[] args) {
        sender.sendMessage("Unknown sub command, try /shop list");
    }
}
```

## Next Steps

- [Permission System](/en/modules/permission): how `@RequiredPermission` intercepts calls
- [Floyd-Backpack Walkthrough](/en/example/floyd-backpack): how a real project organizes commands
