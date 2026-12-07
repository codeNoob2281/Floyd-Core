# Permission System

`@RequiredPermission` uses AspectJ to check permissions at method entry, removing the usual `if (!player.hasPermission(...)) return;` from every method.

## Usage

```java
@Service
public class BackpackService {

    @RequiredPermission("floydbackpack.upgrade")
    public void upgrade(Player player, int level) {
        // Not entered when the permission is missing
    }

    @RequiredPermission(value = "floydbackpack.admin",
            message = "§cAdmins only.",
            tipPermValue = true)
    public void setLevel(Player operator, Player target, int level) {
        // Failure message: §cthe permission [floydbackpack.admin] is required, §cAdmins only.
    }
}
```

## Annotation Attributes

| Attribute | Type | Default | Description |
| --- | --- | --- | --- |
| `value` | `String` | required | Permission node; an empty value throws `PluginBizException` inside the aspect |
| `message` | `String` | `"you don't have permission to execute this command."` | Custom message |
| `tipPermValue` | `boolean` | `false` | Whether to prefix the message with `the permission [xxx] is required, ` |

## Aspect Behaviour

The `@Around` advice in `PermissionAspect` runs in this order:

| Step | Behaviour |
| --- | --- |
| 1 | Read `value`; if empty, throw `PluginBizException("empty permission value is not allowed")` |
| 2 | If any argument is a `ConsoleCommandSender` or `RemoteConsoleCommandSender`, **proceed immediately** (console is treated as fully privileged) |
| 3 | Otherwise find the first `Player` argument; if none, throw `PluginBizException("No Player parameter found ...")` |
| 4 | `player.hasPermission(value)` passes → invoke the method |
| 5 | Otherwise send a red message; return `false` for `boolean` return types, `null` otherwise |

::: warning A Player argument is mandatory
The aspect locates the player **by argument type**; it never guesses from static state. The method signature must contain a `Player` parameter, otherwise every call throws.
:::

## When It Applies

| Condition | Detail |
| --- | --- |
| Target is a Spring bean | The aspect only applies to container-managed objects |
| Method is not `final` | CGLIB cannot enhance `final` methods |
| Class is not `final` | Same reason |
| Invoked through the proxy | In-class self-invocation bypasses the aspect |
| AOP is enabled | Provided by `@EnableAspectJAutoProxy` on `SpringConfig` |

Two ways to fix self-invocation:

```java
// 1. Inject yourself (Spring injects the proxy)
@Autowired
@Lazy
private BackpackService self;

public void outer() {
    self.upgrade(player, 1);   // goes through the proxy
}

// 2. Use AopContext (exposeProxy = true, already enabled)
public void outer() {
    ((BackpackService) AopContext.currentProxy()).upgrade(player, 1);
}
```

## Permission Naming

Prefer `plugin.module.action`:

```
floydbackpack.open
floydbackpack.clear
floydbackpack.upgrade
floydbackpack.admin.setlevel
```

Keep them consistent with `plugin.yml`:

```yaml
permissions:
  floydbackpack.upgrade:
    description: "Upgrade the backpack"
    default: true
  floydbackpack.admin:
    description: "Admin operations (set-level etc.)"
    default: op
```

## PermissionUtil

The command system uses a more lenient helper:

```java
public static boolean hasPermission(CommandSender sender, String permValue) {
    if (StrUtil.isBlank(permValue)) {
        return true;             // no permission configured = open to everyone
    }
    return sender.hasPermission(permValue);
}
```

It is used in two places:

- `SubCommandMethodHandler#invoke`: enforcement of `@SubCommandMapping(permission)`
- `TrieCommandCompleter#complete`: filtering sub-commands during tab completion

::: tip Empty permission means open
Leaving `permission` empty on `@SubCommandMapping` allows **any** sender. Administrative commands must declare a node explicitly.
:::

## Which One to Use

| Scenario | Choice |
| --- | --- |
| Command entry points | `@SubCommandMapping(permission = "...")`, which also filters completion |
| Shared service methods (GUIs, scheduled tasks, other plugins) | `@RequiredPermission` |
| Custom failure text or showing the required node | `@RequiredPermission` |

## Caveats

| Topic | Detail |
| --- | --- |
| Error path | A missing `Player` argument throws `PluginBizException`; it does not silently allow |
| Console | Console calls always pass; check `sender instanceof Player` yourself when it matters |
| Return value | On denial the method returns `null`/`false`; callers using the result must null-check |
| Cost | One `hasPermission` call per invocation, negligible |

## Next Steps

- [Command System](/en/modules/command): command-level permissions and completion filtering
- [Floyd-Backpack Walkthrough](/en/example/floyd-backpack): how permission constants are organized
