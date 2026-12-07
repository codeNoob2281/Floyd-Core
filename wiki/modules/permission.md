# 权限系统

`@RequiredPermission` 用 AspectJ 在方法入口做权限校验，省掉每个方法开头那几行 `if (!player.hasPermission(...)) return;`。

## 用法

```java
@Service
public class BackpackService {

    @RequiredPermission("floydbackpack.upgrade")
    public void upgrade(Player player, int level) {
        // 权限不足时不会进入方法体
    }

    @RequiredPermission(value = "floydbackpack.admin",
            message = "§c仅管理员可执行此操作。",
            tipPermValue = true)
    public void setLevel(Player operator, Player target, int level) {
        // 失败提示：§cthe permission [floydbackpack.admin] is required, §c仅管理员可执行此操作。
    }
}
```

## 注解属性

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `value` | `String` | 必填 | 权限节点，空串会在切面里抛 `PluginBizException` |
| `message` | `String` | `"you don't have permission to execute this command."` | 自定义提示 |
| `tipPermValue` | `boolean` | `false` | 是否在提示前拼接 `the permission [xxx] is required, ` |

## 切面行为

`PermissionAspect` 的 `@Around` 逻辑按顺序执行：

| 步骤 | 行为 |
| --- | --- |
| 1 | 取注解的 `value`，为空则抛 `PluginBizException("empty permission value is not allowed")` |
| 2 | 参数中只要有 `ConsoleCommandSender` 或 `RemoteConsoleCommandSender`，**直接放行**（控制台视为拥有全部权限） |
| 3 | 否则在参数中找第一个 `Player`；找不到抛 `PluginBizException("No Player parameter found ...")` |
| 4 | `player.hasPermission(value)` 通过则执行方法 |
| 5 | 不通过：向玩家发送红色提示；方法返回值是 `boolean` 时返回 `false`，否则返回 `null` |

::: warning 必须有 Player 参数
切面靠**参数类型**找玩家，不会去猜 `getPlayer()` 之类的静态状态。方法签名里必须有一个 `Player` 参数，否则每次调用都会抛异常。
:::

## 生效条件

| 条件 | 说明 |
| --- | --- |
| 目标是 Spring Bean | 切面只对容器管理的对象生效 |
| 方法不是 `final` | CGLIB 代理无法增强 `final` 方法 |
| 类不是 `final` | 同上 |
| 通过代理调用 | 同类内部自调用不经过代理，注解不会触发 |
| 已开启 AOP | `SpringConfig` 上的 `@EnableAspectJAutoProxy` 提供 |

自调用场景的两种解法：

```java
// 1. 注入自身（Spring 会注入代理对象）
@Autowired
@Lazy
private BackpackService self;

public void outer() {
    self.upgrade(player, 1);   // 走代理
}

// 2. 使用 AopContext（需要 exposeProxy = true，框架已开启）
public void outer() {
    ((BackpackService) AopContext.currentProxy()).upgrade(player, 1);
}
```

## 权限节点命名

推荐 `插件名.模块.操作`：

```
floydbackpack.open
floydbackpack.clear
floydbackpack.upgrade
floydbackpack.admin.setlevel
```

与 `plugin.yml` 中的声明保持一致：

```yaml
permissions:
  floydbackpack.upgrade:
    description: "升级背包"
    default: true
  floydbackpack.admin:
    description: "管理员权限（set-level 等）"
    default: op
```

## PermissionUtil

命令系统内部的权限判断用的是一个更宽松的工具：

```java
public static boolean hasPermission(CommandSender sender, String permValue) {
    if (StrUtil.isBlank(permValue)) {
        return true;             // 未配置权限 = 所有人可用
    }
    return sender.hasPermission(permValue);
}
```

它被两处使用：

- `SubCommandMethodHandler#invoke`：`@SubCommandMapping(permission)` 的校验
- `TrieCommandCompleter#complete`：Tab 补全时按权限过滤子命令

::: tip 空权限等于开放
`@SubCommandMapping` 的 `permission` 留空表示**任何发送者**都能执行。如果命令是管理向的，务必显式声明权限节点。
:::

## 两种校验方式怎么选

| 场景 | 选择 |
| --- | --- |
| 命令入口 | `@SubCommandMapping(permission = "...")`，顺带获得补全过滤 |
| 服务层公共方法（可能被 GUI、定时任务、其他插件调用） | `@RequiredPermission` |
| 需要自定义提示文案 / 想提示所需权限 | `@RequiredPermission` |

## 注意事项

| 事项 | 说明 |
| --- | --- |
| 异常路径 | 方法参数里没有 `Player` 时抛的是 `PluginBizException`，不会静默放行 |
| 控制台 | 控制台调用总是放行，需要区分来源时在方法内自行判断 `sender instanceof Player` |
| 返回值 | 权限不足时返回 `null`/`false`，调用方若直接使用返回值需判空 |
| 性能 | 切面只在方法调用时做一次 `hasPermission`，开销可忽略 |

## 下一步

- [命令系统](/modules/command)：命令级权限与补全过滤
- [Floyd-Backpack 剖析](/example/floyd-backpack)：权限常量如何组织
