# 实战：Floyd-Backpack 剖析

[Floyd-Backpack](https://github.com/codeNoob2281) 是框架的"一号用户"——一个功能完整的玩家背包插件，几乎用到了 Floyd-Core 的每个模块。本页按"框架能力 → 项目实现"的顺序拆解它，作为落地参考。

## 项目坐标

| 项 | 值 |
| --- | --- |
| artifact | `com.codefish.mc:floyd-backpack:1.2.0` |
| 框架版本 | `floyd-core:1.0.6` |
| 服务端 API | `paper-api:1.21.11-R0.1-SNAPSHOT` |
| 打包 | `maven-shade-plugin`（框架依赖全部打进去） |
| 根命令 | `/backpack`（别名 `/bp`） |

::: tip 版本差异说明
该项目使用 1.0.6，本仓库当前是 1.0.7-SNAPSHOT。两者在命令与配置 API 上一致，差异集中在内部重构。
:::

## 目录结构

```
com.floyd.backpack
├── FloydBackpackPlugin           # 主类，继承 FloydPlugin
├── BackpackPluginAccessor        # 静态访问器（取插件实例/数据目录）
├── command
│   ├── BackpackSubCmdHandler     # open / reload / help / version / save-all / fallback
│   ├── BackpackClearCmdHandler   # clear / clear confirm / clear cancel
│   ├── BackpackUpgradeCmdHandler # upgrade / set-level
│   ├── AbstractCmdHandler        # 命令处理器公共父类
│   └── completer                 # 参数补全器（背包等级）
├── setting
│   ├── SettingsReloadManager     # 配置重载入口
│   └── properties                # UpgradeSettings / AutosaveSettings / CmdClearBackPackSettings
├── message                       # I18nMessageHolder 实现，按命令分文件
├── service                       # PlayerBackpackManager / ConfirmOperationManager
├── event                         # Bukkit 事件监听器
├── injection / EventRegistry     # @Bean 手工装配
├── ui                            # GUI
└── placeholder                   # PlaceholderAPI 扩展
```

## 主类

```java
public class FloydBackpackPlugin extends FloydPlugin {

    @Override
    public String getPluginName() {
        return "Floyd-Backpack";
    }

    @Override
    protected void initialize() {
        registerEventListener();       // 把 Spring Bean 交给 Bukkit
        registerPlaceholderExpansion();
        initDataDirs();
    }

    @Override
    protected void cleanup() {
        PlayerBackpackManager manager = getApplicationContext().getBean(PlayerBackpackManager.class);
        manager.destroy();
        manager.saveAllBackpack(true); // 停服前落盘
    }

    @Override
    protected List<Class<?>> getCustomConfigClasses() {
        return List.of(SpringApplication.class);
    }

    @Configuration
    @ComponentScan(basePackages = {"com.floyd.backpack", "com.floyd.core"})
    public static class SpringApplication {
    }
}
```

要点：

1. **两个包都要扫描**。`com.floyd.backpack` 是自己的 Bean，`com.floyd.core` 是框架的 Bean，少一个就会缺组件。
2. `cleanup()` 在容器关闭前执行，所以还能安全地 `getBean` 并写盘。
3. 自定义横幅通过 `getBanner()` 返回 ASCII Art，框架按行输出。

## 命令组织

三个处理器共享根命令 `backpack`，框架自动合并：

| 类 | 子命令 | 权限常量 |
| --- | --- | --- |
| `BackpackSubCmdHandler` | （根）、`open`、`reload`、`help`、`version`、`save-all` | `OPEN_BACKPACK` 等 |
| `BackpackClearCmdHandler` | `clear`、`clear confirm`、`clear cancel` | `CLEAR_BACKPACK` |
| `BackpackUpgradeCmdHandler` | `upgrade`、`set-level` | `UPGRADE_BACKPACK` / `ADMIN_BACKPACK` |

### 根命令与兜底

```java
@SubCommandMapping(commands = {}, permission = PermConstant.OPEN_BACKPACK)
public boolean onRootCmd(CommandSender sender) {
    return onOpenBackpackCmd(sender);   // /backpack 等价于 /backpack open
}

@SubCommandMapping(isFallback = true)
public boolean onErrorCmd(CommandSender sender) {
    onShowHelpCmd(sender);              // 未知子命令打印帮助
    return false;                       // 返回 false 让 Bukkit 也打一遍 usage
}
```

注意 `commands = {}`（默认值）是"根命令本身"，与 `isFallback = true`（未知子命令兜底）是两种不同的映射。

### 多段子命令：二次确认流程

```java
@SubCommandMapping(commands = "clear", permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearBackpackCmd(CommandSender sender) { ... }          // /backpack clear

@SubCommandMapping(commands = {"clear", "confirm"}, permission = ...)
public boolean onClearConfirmCmd(CommandSender sender) { ... }           // /backpack clear confirm

@SubCommandMapping(commands = {"clear", "cancel"}, permission = ...)
public boolean onClearCancelCmd(CommandSender sender) { ... }            // /backpack clear cancel
```

`commands` 的每个元素对应命令的一个路径段，Tab 补全会自动出现 `confirm` / `cancel`。

### 参数绑定 + 自定义补全器

```java
@SubCommandMapping(commands = "set-level", permission = PermConstant.ADMIN_BACKPACK)
public void onSetLevelCmd(CommandSender sender,
                          @SubCommandParam(index = 0, description = "target player",
                                  completer = ParameterCompleterFactory.ONLINE_PLAYERS) Player targetPlayer,
                          @SubCommandParam(index = 1, description = "target level",
                                  completer = NamedParameterCompleter.BACKPACK_LEVEL) Integer targetLevel) {
    // ...
}
```

补全器本身是一个带 Bean 名的 `@Component`：

```java
@Component(NamedParameterCompleter.BACKPACK_LEVEL)
public class BackpackLevelParamCompleter implements ParameterCompleter {

    private final PluginSettingsManager settings;

    public BackpackLevelParamCompleter(PluginSettingsManager settings) {
        this.settings = settings;
    }

    @Override
    public List<String> complete(CommandSender sender, String partial) {
        int maxLevel = settings.getProperty(UpgradeSettings.MAX_LEVEL);
        return IntStream.rangeClosed(1, maxLevel)
                .mapToObj(String::valueOf)
                .filter(s -> s.startsWith(partial))
                .toList();
    }
}
```

::: tip 补全器名字收敛成常量
项目用 `NamedParameterCompleter.BACKPACK_LEVEL = "backpackLevelParamCompleter"` 把 Bean 名收成常量，避免注解里写裸字符串。
:::

## 配置项组织

按业务拆分 `PluginSettingsHolder`，一个文件一类配置：

```java
@Component
public class UpgradeSettings implements PluginSettingsHolder {

    @Comment("Whether backpack upgrade is enabled")
    public static final BooleanProperty ENABLED = newProperty("upgrade.enabled", true);

    @Comment("Maximum backpack level")
    public static final IntegerProperty MAX_LEVEL = newProperty("upgrade.max-level", 10);

    @Comment("Slot count of each level, index 0 = level 1")
    public static final ListProperty<Integer> LEVELS = new ListProperty<>(
            "upgrade.levels", PrimitivePropertyType.INTEGER, 15, 25, 35, 53, 65, 73, 128, 156, 256, 516);
}
```

最终汇总成一份 `config.yml`：

```yaml
logging:
  file:
    enable: true
  level: INFO
command:
  backpack:
    clear:
      enable: true
      need-confirm: true
      confirm-interval: 5000
i18n:
  locale: zh_cn
autosave:
  enable: true
  interval: 300000
upgrade:
  enabled: true
  max-level: 10
  levels: [ 15, 25, 35, 53, 65, 73, 128, 156, 256, 516 ]
```

## 消息组织

按命令拆分 `I18nMessageHolder`，一个命令一个类：

```java
@Component
public class CommandBackpackClearMsg implements I18nMessageHolder {

    public static final LocaleMessage CLEARED =
            LocaleMessage.of("command.backpack.clear.cleared",
                    "§a已从背包中清除 §c{0}§a 个物品。");

    public static final LocaleMessage CONFIRM_DELETE =
            LocaleMessage.of("command.backpack.clear.confirm-delete",
                    "§e请再次输入 §c/backpack clear confirm §e以确认清空。");
}
```

语言文件放 `src/main/resources/language/{en,zh_cn,zh_tw}.yml`，服务器上则位于 `plugins/FloydBackpack/language/`，管理员可直接改后者。

## 重载链路

插件的 `reload()` 是一个很好的"重载清单"范本：

```java
protected synchronized boolean reload() {
    // 1. 配置 + 所有 SettingsReloadAware
    settingsReloadManager.reload();
    // 2. 依赖配置的派生状态
    playerBackpackManager.reloadLevelMapping();
    // 3. 定时任务周期
    confirmOperationManager.reload();
    playerBackpackManager.reloadAutosaveTask();
    // 4. 日志系统（很容易漏）
    ConsoleLoggerFactory.reloadFromConfig(
            applicationContext.getBean(PluginSettingsManager.class));
    return true;
}
```

::: warning 别忘了日志重载
`PluginSettingsManager.reload()` **不会**自动刷新日志级别与文件开关，必须额外调用 `ConsoleLoggerFactory.reloadFromConfig(...)`。
:::

## 踩坑记录

| 现象 | 根因 | 解法 |
| --- | --- | --- |
| 启动即 NPE 在 `CommandDispatcher` | `plugin.yml` 里没有 `backpack` 命令 | 声明根命令（含别名） |
| 命令全部无响应 | `@ComponentScan` 只扫了业务包 | 补上 `com.floyd.core` |
| 改了语言文件没生效 | 服务器上存在旧的 `language/*.yml`，优先级高于 jar 内 | 覆盖数据目录文件或删掉让它重新生成 |
| 改 `logging.level` 无效 | 没有调用 `ConsoleLoggerFactory.reloadFromConfig` | 在 reload 流程里补上 |
| 升级后找不到类 | 没有 shade 框架依赖 | 引入 `maven-shade-plugin` |
| `set-level` 传入离线玩家没提示 | `Player` 转换失败会先抛异常并提示，方法体不会执行 | 提示由框架统一给出，方法内的 `null` 判断只是兜底 |

## 可复用清单

从该项目可以直接抄走的模式：

1. 主类只做"装配"：注册监听器、初始化目录、定义扫描范围。
2. 一个根命令拆多个处理器类，按业务分文件。
3. 权限、消息、配置都收敛成常量类/`@Component`，注解里只引用常量。
4. 重载逻辑集中在一个 `reload()` 方法里，顺序固定：配置 → 派生状态 → 定时任务 → 日志。
5. `cleanup()` 里保存数据，`onDisable` 之后框架才关闭容器。

## 下一步

- [命令系统](/modules/command)：完整注解参考
- [配置管理](/guide/configuration)：`PluginSettingsHolder` 细节
