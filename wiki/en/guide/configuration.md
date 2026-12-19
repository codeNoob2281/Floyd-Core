# Configuration

Configuration is built on [ConfigMe](https://github.com/AuthMe/ConfigMe): declare properties as static `Property` constants, read strongly typed values, and let the framework keep comments and fill in missing keys when it writes back.

## Built-in Properties

The framework ships two holders under `com.floyd.core.settings.properties`:

| Property | Path | Default |
| --- | --- | --- |
| `LoggingSettings.ENABLE_LOGGING_FILE` | `logging.file.enable` | `true` |
| `LoggingSettings.LEVEL` | `logging.level` | `INFO` |
| `I18nSettings.LOCALE` | `i18n.locale` | `Locale.getDefault().toString()` |

Resulting `config.yml` fragment:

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

There is also a `DatabaseSettings` group (`database.*`), but it is registered **only when the plugin is annotated with `@EnableDatabase`**; without it those keys are never generated — see [Database](/en/modules/database/connection).

## Declaring Your Own Properties

A settings class is a `@Component` implementing `PluginSettingsHolder` with static property constants:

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

Rules:

- The class must be a `@Component`; `SettingConfiguration` injects `List<PluginSettingsHolder>` and merges them into one `ConfigurationData`.
- Properties must be `public static`, otherwise ConfigMe cannot see them.
- `@Comment` is written into the generated `config.yml`; keep comments in English.
- Lists use `ListProperty` with a `PrimitivePropertyType`; enums use `newProperty(MyEnum.class, path, default)`.

## Reading Values

Inject `PluginSettingsManager` (it is a `SettingsManagerImpl` subclass):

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

## Where the File Lives

`SettingConfiguration` binds `PluginSettingsManager` to `<data folder>/config.yml`:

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

- Ship an initial `src/main/resources/config.yml`; `saveDefaultConfig()` extracts it on first start.
- Even without a bundled file, `PlainMigrationService` fills in missing keys and writes the file back on `reload()`.
- New properties need no manual edit on the server: one reload appends them.

## Reloading

`PluginSettingsManager.reload()` does two things:

```java
@Override
public void reload() {
    super.reload();                                   // re-read the file
    settingsReloadListeners.forEach(listener ->       // notify every listener
            listener.onSettingsReload(this));
}
```

Listeners are all beans implementing `SettingsReloadAware`, collected automatically (`@Autowired @Lazy List<SettingsReloadAware>`).

### Writing a Reload Callback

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

### Triggering a Reload

Call it from a command, and remember to refresh logging too:

```java
@SubCommandMapping(commands = "reload", permission = "myplugin.reload")
public void reload(CommandSender sender) {
    pluginSettingsManager.reload();                              // config + all listeners
    ConsoleLoggerFactory.reloadFromConfig(pluginSettingsManager); // log level / file switch
    sender.sendMessage("Reloaded.");
}
```

::: warning Reload has limits
Reload only covers config and language files. Task periods, pools and Bukkit registrations must be rebuilt in your own `onSettingsReload` (for example `reloadAutosaveTask()`).
:::

## Versus `getConfig()`

| Aspect | `getConfig()` (Bukkit) | `PluginSettingsManager` (ConfigMe) |
| --- | --- | --- |
| Typing | Manual `getInt` / `getString` | Compile-time `Property<T>` |
| Defaults | Scattered in code | Declared next to the property |
| Missing keys | `null`/0, prone to NPEs | Filled in and written back |
| Comments | Hand-written, easily lost | Maintained from `@Comment` |
| Reload notification | None | `SettingsReloadAware` callbacks |

Both can coexist, but new code should go through ConfigMe.

## Next Steps

- [Internationalization](/en/guide/i18n): the ConfigMe-based language file system
- [Logging](/en/guide/logging): what the `logging.*` properties control
