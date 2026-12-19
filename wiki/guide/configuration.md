# 配置管理

配置系统基于 [ConfigMe](https://github.com/AuthMe/ConfigMe)：把配置项声明成静态 `Property` 常量，读取时拿到的是强类型值，写回时自动保留注释、补齐缺失项。

## 内置配置项

框架自带两组配置，定义在 `com.floyd.core.settings.properties`：

| 配置项 | 路径 | 默认值 |
| --- | --- | --- |
| `LoggingSettings.ENABLE_LOGGING_FILE` | `logging.file.enable` | `true` |
| `LoggingSettings.LEVEL` | `logging.level` | `INFO` |
| `I18nSettings.LOCALE` | `i18n.locale` | `Locale.getDefault().toString()` |

对应的 `config.yml` 片段：

```yaml
logging:
  file:
    # Enable logging to a file
    enable: true
  # Log level
  level: INFO
i18n:
  # Locale to use for internationalization
  locale: zh_cn
```

另有一组 `DatabaseSettings`（`database.*`），但**仅当插件标注 `@EnableDatabase` 时**才注册，未启用则不会生成这些键；字段与默认值见[数据库](/modules/database/connection)。

## 声明自己的配置项

一个配置类 = 实现 `PluginSettingsHolder` 的 `@Component`，内部用静态常量声明属性：

```java
@Component
public class UpgradeSettings implements PluginSettingsHolder {

    @Comment("Whether backpack upgrade is enabled")
    public static final BooleanProperty ENABLED = newProperty("upgrade.enabled", true);

    @Comment("Maximum backpack level")
    public static final IntegerProperty MAX_LEVEL = newProperty("upgrade.max-level", 10);

    @Comment("Slot count of each level, index 0 = level 1")
    public static final ListProperty<Integer> LEVELS =
            new ListProperty<>("upgrade.levels", PrimitivePropertyType.INTEGER,
                    15, 25, 35, 53, 65);

    @Comment("Upgrade cost from L(index+1) to L(index+2)")
    public static final ListProperty<Long> UPGRADE_COSTS =
            new ListProperty<>("upgrade.costs", PrimitivePropertyType.LONG,
                    50000L, 160000L, 460000L, 510000L);
}
```

要点：

- 类必须是 `@Component`，`SettingConfiguration` 会注入 `List<PluginSettingsHolder>` 并汇总成一份 `ConfigurationData`。
- 属性必须是 `public static`，否则 ConfigMe 扫描不到。
- `@Comment` 会写进生成的 `config.yml`，请用英文（与代码注释规范一致）。
- 列表用 `ListProperty` + `PrimitivePropertyType`；枚举用 `newProperty(MyEnum.class, path, default)`。

## 读取配置

注入 `PluginSettingsManager`（它就是 ConfigMe 的 `SettingsManagerImpl` 子类）：

```java
@Service
public class UpgradeService {

    private final PluginSettingsManager settings;

    public UpgradeService(PluginSettingsManager settings) {
        this.settings = settings;
    }

    public boolean isEnabled() {
        return settings.getProperty(UpgradeSettings.ENABLED);
    }

    public int maxLevel() {
        return settings.getProperty(UpgradeSettings.MAX_LEVEL);
    }

    public long costOf(int level) {
        return settings.getProperty(UpgradeSettings.UPGRADE_COSTS).get(level - 1);
    }
}
```

## 配置文件的位置与生成

`SettingConfiguration` 把 `PluginSettingsManager` 绑定到 `<数据目录>/config.yml`：

```java
@Bean
PluginSettingsManager pluginSettingsManager(List<PluginSettingsHolder> holders) {
    Path configPath = Paths.get(FloydPlugin.getPluginDataPath().toString(), "config.yml");
    YamlFileResource resource = new YamlFileResource(configPath);
    ConfigurationData data = ConfigurationDataBuilder.createConfiguration(
            holders.stream().map(SettingsHolder::getClass).collect(Collectors.toSet()));
    return new PluginSettingsManager(resource, data, new PlainMigrationService());
}
```

- 建议在 `src/main/resources/config.yml` 放一份初始配置，`saveDefaultConfig()` 会在首次启动时释放到数据目录。
- 即使 jar 内没有 `config.yml`，`reload()` 时 `PlainMigrationService` 也会补齐缺失键并写回文件。
- 新增配置项后无需手动改线上文件：重载一次就会自动追加。

## 重载

`PluginSettingsManager.reload()` 做了两件事：

```java
@Override
public void reload() {
    super.reload();                                   // 重新读取文件
    settingsReloadListeners.forEach(listener ->       // 通知所有监听者
            listener.onSettingsReload(this));
}
```

监听者是所有实现 `SettingsReloadAware` 的 Bean，由 Spring 自动收集（`@Autowired @Lazy List<SettingsReloadAware>`）。

### 编写重载回调

```java
@Service
public class UpgradeCache implements SettingsReloadAware {

    private volatile int maxLevel;

    @Override
    public void onSettingsReload(PluginSettingsManager settings) {
        this.maxLevel = settings.getProperty(UpgradeSettings.MAX_LEVEL);
    }
}
```

### 触发重载

在命令里调用即可，注意别忘了同时刷新日志系统：

```java
@SubCommandMapping(commands = "reload", permission = "myplugin.reload")
public void reload(CommandSender sender) {
    pluginSettingsManager.reload();                       // 配置 + 所有 SettingsReloadAware
    ConsoleLoggerFactory.reloadFromConfig(pluginSettingsManager); // 日志级别/文件开关
    sender.sendMessage("Reloaded.");
}
```

::: warning 重载不是万能的
重载只覆盖配置与语言文件。定时任务周期、已创建的对象池、Bukkit 注册项等需要你在 `onSettingsReload` 里自行重建（例如 `reloadAutosaveTask()`）。
:::

## 与 `getConfig()` 的区别

| 维度 | `getConfig()`（Bukkit） | `PluginSettingsManager`（ConfigMe） |
| --- | --- | --- |
| 类型 | 手动 `getInt` / `getString` | 编译期强类型 `Property<T>` |
| 默认值 | 代码里散落 | 与属性声明写在一起 |
| 缺失项 | 返回 `null`/0，容易 NPE | 自动补齐并写回 |
| 注释 | 手写，易被覆盖 | `@Comment` 自动维护 |
| 重载通知 | 无 | `SettingsReloadAware` 回调 |

两者可以共存，但建议新代码统一走 ConfigMe。

## 下一步

- [国际化](/guide/i18n)：同样基于 ConfigMe 的语言文件体系
- [日志系统](/guide/logging)：`logging.*` 配置项的作用
