# 命令系统

命令模块是框架里最"重"的部分：用注解描述命令树，框架负责注册、分发、权限校验、参数绑定和 Tab 补全。

## 工作机制

```
插件启动
   │
   ├─ CommandDispatcher（BeanPostProcessor）
   │     收集所有 Bean，交给每个 CommandHandlerAdapter 判断是否支持
   │
   ├─ SubCommandHandlerAdapter
   │     解析 @SubCommandHandler 根命令 + 所有 @SubCommandMapping 方法
   │
   ├─ 合并：相同根命令的映射表合并为一份（MergeableCommandHandlerMapping）
   │
   └─ SmartInitializingSingleton#afterSingletonsInstantiated
         Bukkit.getPluginCommand(root).setExecutor(new SubCommandExecutor(mapping))
```

运行期：

```
/myplugin admin kick Steve
    │
    ├─ 前缀匹配：admin → admin kick（最长匹配优先）
    ├─ 剩余参数：[Steve] 传给方法
    ├─ 权限：@SubCommandMapping.permission
    └─ 参数绑定 → 反射调用
```

## 声明根命令

```java
@SubCommandHandler(rootCommand = "myplugin")
public class MyCommandHandler {
    // ...
}
```

`@SubCommandHandler` 已被 `@Component` 元注解标记，因此只要在 `@ComponentScan` 范围内就会自动成为 Bean。

::: warning 根命令必须存在于 plugin.yml
分发器调用 `Bukkit.getPluginCommand(rootCommand)` 获取命令对象，未声明会得到 `null` 并抛 NPE。子命令**不需要**在 `plugin.yml` 中声明。
:::

```yaml
commands:
  myplugin:
    description: Demo command
    aliases: [ mp ]
```

## 映射方法

```java
@SubCommandMapping(commands = "reload", permission = "myplugin.reload")
public void reload(CommandSender sender) { /* ... */ }
```

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `commands` | `String[]` | `{}` | 子命令路径，每段一个元素；空数组表示根命令本身 |
| `permission` | `String` | `""` | 执行所需权限，空串表示不校验 |
| `isFallback` | `boolean` | `false` | 是否为兜底处理器（未匹配任何子命令时调用） |

路径就是逐段的数组：

```java
@SubCommandMapping(commands = {"clear", "confirm"})
public boolean onClearConfirm(CommandSender sender) { ... }
// 对应 /myplugin clear confirm
```

### 根命令本身

`commands = {}`（默认值）表示"只输入根命令"时执行：

```java
@SubCommandMapping
public void root(CommandSender sender) {
    sender.sendMessage("Use /myplugin help");
}
```

### 兜底处理器

```java
@SubCommandMapping(isFallback = true)
public void fallback(CommandSender sender, String[] args) {
    sender.sendMessage("Unknown sub command: " + String.join(" ", args));
}
```

- 只在没有任何子命令匹配时调用；
- 一个根命令只允许**一个** fallback，重复注册会在启动期抛 `IllegalArgumentException`；
- fallback 拿到的 `args` 是完整参数（不含根命令）。

### 多处理器共享根命令

同一个根命令可以由多个类分别实现，框架会自动合并：

```java
@SubCommandHandler(rootCommand = "backpack")
public class BackpackClearCmdHandler { /* clear, clear confirm, clear cancel */ }

@SubCommandHandler(rootCommand = "backpack")
public class BackpackUpgradeCmdHandler { /* upgrade, set-level */ }
```

::: danger 重复映射键会启动失败
合并时若出现相同路径（例如两个类都写了 `clear`），会抛 `IllegalArgumentException: Duplicate mapping key: clear`。这是刻意的：命令冲突应该在启动期暴露，而不是运行期随机命中。
:::

## 匹配规则

`SubCommandHandlerMapping` 用前缀逐段匹配，**最长匹配优先**：

| 输入 | 匹配到的映射 | 传给方法的参数 |
| --- | --- | --- |
| `/myplugin` | `commands = {}` | `[]` |
| `/myplugin clear` | `clear` | `[]` |
| `/myplugin clear confirm` | `clear confirm` | `[]` |
| `/myplugin clear confirm extra` | `clear confirm` | `[extra]` |

也就是说：子命令路径之后的所有参数都会原样交给方法，由参数绑定决定怎么用。

## 返回值

| 方法返回 | 效果 |
| --- | --- |
| `void` | 视为处理成功（`commandValid = true`） |
| `boolean` | 直接作为 `commandValid`，`false` 时 Bukkit 会显示用法提示 |
| `SubCommandInvokeResult` | 使用其中的 `commandValid` |

```java
@SubCommandMapping(commands = "clear", permission = "myplugin.clear")
public boolean clear(CommandSender sender) {
    if (!(sender instanceof Player player)) {
        return false;   // Bukkit 会打印 /myplugin 的 usage
    }
    // ...
    return true;
}
```

## 参数绑定

方法参数有四种写法，由 `ParameterResolver` 在**启动期**解析成绑定元数据（调用时不再反射扫描注解）。

| 写法 | 绑定来源 |
| --- | --- |
| `CommandSender sender` | 命令发送者（玩家或控制台） |
| `String[] args` | 子命令路径之后的原始参数 |
| `@SubCommandParam(...) T value` | 按位置从参数数组转换 |
| `@SubCommandBody MyPojo body` | 把多个参数绑定到一个 POJO |

::: danger 未注解的参数会启动失败
除 `CommandSender`、`String[]` 之外，任何没有 `@SubCommandParam` / `@SubCommandBody` 的参数都会在启动期抛：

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

| 属性 | 默认 | 说明 |
| --- | --- | --- |
| `index` | 必填 | 参数下标（0 起），**从子命令路径之后开始计数** |
| `description` | `""` | 出错提示里的参数名 |
| `required` | `true` | 缺失时是否报错 |
| `defaultValue` | `""` | `required = false` 且缺失时使用的默认值（字符串，会再做类型转换） |
| `completer` | `""` | 补全器的 **Bean 名** |

`required = false` 且无默认值时的取值：基本类型取 `0` / `false`，对象类型取 `null`。

### @SubCommandBody

参数较多时用一个 POJO 承接，字段上继续使用 `@SubCommandParam`：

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

POJO 需要有**无参构造器**，字段可以是 `private`（框架会 `setAccessible(true)`）。

### 类型转换

`TypeConverter` 先尝试所有自定义 `TypeConvertProvider`，再走默认实现：

| 目标类型 | 支持的写法 |
| --- | --- |
| `String` | 原样返回 |
| `int` / `Integer` | `Integer.parseInt` |
| `long` / `Long` | `Long.parseLong` |
| `double` / `Double` | `Double.parseDouble` |
| `float` / `Float` | `Float.parseFloat` |
| `boolean` / `Boolean` | `true/false`、`yes/no`、`on/off`、`1/0`（忽略大小写） |
| 任意 `enum` | 枚举常量名，忽略大小写 |
| `UUID` | `UUID.fromString` |
| `Player` | `Bukkit.getPlayer(name)`，在线才成功 |

转换失败会向发送者回一条红色提示，方法不会被执行：

```
Invalid value for level (index=1): 'abc' (Cannot convert 'abc' to Integer)
```

::: tip 离线玩家
`Player` 转换只查在线玩家。需要操作离线玩家时，请绑定 `UUID` 或 `String`，再自行调用 `Bukkit.getOfflinePlayer(...)`；也可以用内置的 `ParameterCompleterFactory.OFFLINE_PLAYERS` 做补全。
:::

## Tab 补全

补全分两级，先子命令、后参数：

```java
public List<String> onTabComplete(...) {
    // 1. 子命令树补全（带权限过滤）
    List<String> results = commandCompleter.nextArgs(player, command.getName(), args);
    if (results != null && !results.isEmpty()) {
        return results;
    }
    // 2. 参数级补全
    return methodHandler.completeParam(sender, argIdx, args[args.length - 1]);
}
```

子命令补全用 `TrieCommandCompleter` 存储 `root sub sub` 形式的命令串，并记录每个串对应的权限；玩家没有权限的子命令**不会出现在补全列表里**。

### 内置参数补全器

| 常量 | Bean 名 | 行为 |
| --- | --- | --- |
| `ParameterCompleterFactory.ONLINE_PLAYERS` | `OnlinePlayersParameterCompleter` | 在线玩家名，按前缀过滤 |
| `ParameterCompleterFactory.OFFLINE_PLAYERS` | `OfflinePlayersParameterCompleter` | 离线玩家名 |

### 自定义补全器

实现 `ParameterCompleter` 并用 Bean 名注册：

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

然后在注解里引用 Bean 名：

```java
@SubCommandParam(index = 1, completer = NamedParameterCompleter.BACKPACK_LEVEL) Integer level
```

::: warning 补全器名写错会抛异常
`ParameterCompleterFactory.create(name)` 直接 `getBean(name)`，名字不存在时抛 `IllegalArgumentException: No such parameter completer: xxx`。建议像上面的 `NamedParameterCompleter` 一样把名字收敛成常量。
:::

## 命令权限 vs 方法权限

| 方式 | 位置 | 行为 |
| --- | --- | --- |
| `@SubCommandMapping(permission = "...")` | 命令映射 | 分发前校验，失败回红色提示，同时用于 Tab 补全过滤 |
| `@RequiredPermission("...")` | 任意 Bean 方法 | AOP 拦截，见[权限系统](/modules/permission) |

命令里推荐用 `@SubCommandMapping(permission)`：它同时影响补全，且失败时不会进入方法体。

## 扩展点

`CommandDispatcher` 通过 `ObjectProvider<List<CommandHandlerAdapter>>` 收集适配器。实现 `CommandHandlerAdapter` 并注册为 Bean，就能支持新的注解风格（例如自己的 `@MyCommand`）：

```java
public interface CommandHandlerAdapter {
    boolean support(Object handler);
    CommandHandlerMapping getCommandHandlerMapping(Object handler);
}
```

## 启动期校验清单

| 校验 | 触发时机 | 异常 |
| --- | --- | --- |
| 根命令为空 | 解析处理器 | `IllegalArgumentException: SubCommandHandler annotation value cannot be empty` |
| 根命令不存在于 plugin.yml | 注册执行器 | `NullPointerException` |
| 路径重复 | 合并映射表 | `Duplicate mapping key: xxx` |
| 两个 fallback | 注册处理器 | `Only one fallback handler is allowed` |
| 根命令重复且不可合并 | 合并映射表 | `Duplicate root command: xxx` |
| 参数未注解 / 类型不支持 | 解析方法参数 | `Unsupported parameter type at position N` |

把这些错误都留到启动期，是框架有意为之——线上不该出现"命令突然不响应"的情况。

## 完整示例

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

## 下一步

- [权限系统](/modules/permission)：`@RequiredPermission` 的拦截细节
- [Floyd-Backpack 剖析](/example/floyd-backpack)：真实项目里的命令组织方式
