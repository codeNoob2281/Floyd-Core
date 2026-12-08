# In Action: Floyd-Backpack Walkthrough

Floyd-Backpack is the framework's first real user — a complete player backpack plugin that exercises nearly every Floyd-Core module. This page walks through it capability by capability as an implementation reference.

## Project Facts

| Item | Value |
| --- | --- |
| artifact | `com.codefish.mc:floyd-backpack:1.2.0` |
| Framework version | `floyd-core:1.0.6` |
| Server API | `paper-api:1.21.11-R0.1-SNAPSHOT` |
| Packaging | `maven-shade-plugin` (framework dependencies bundled) |
| Root command | `/backpack` (alias `/bp`) |

::: tip Version note
The project is built against Floyd-Core 1.0.6; its command and configuration APIs match the current release, with differences confined to internal refactors.
:::

## Layout

```
com.floyd.backpack
├── FloydBackpackPlugin           # main class, extends FloydPlugin
├── BackpackPluginAccessor        # static accessor (plugin instance, data path)
├── command
│   ├── BackpackSubCmdHandler     # open / reload / help / version / save-all / fallback
│   ├── BackpackClearCmdHandler   # clear / clear confirm / clear cancel
│   ├── BackpackUpgradeCmdHandler # upgrade / set-level
│   ├── AbstractCmdHandler        # shared handler base class
│   └── completer                 # parameter completers
├── setting
│   ├── SettingsReloadManager     # reload entry point
│   └── properties                # UpgradeSettings / AutosaveSettings / CmdClearBackPackSettings
├── message                       # I18nMessageHolder implementations, one per command
├── service                       # PlayerBackpackManager / ConfirmOperationManager
├── event                         # Bukkit listeners
├── injection / EventRegistry     # manual @Bean wiring
├── ui                            # GUIs
└── placeholder                   # PlaceholderAPI expansion
```

## Main Class

```java
public class FloydBackpackPlugin extends FloydPlugin {

    @Override
    public String getPluginName() {
        return "Floyd-Backpack";
    }

    @Override
    protected void initialize() {
        registerEventListener();       // hand Spring beans to Bukkit
        registerPlaceholderExpansion();
        initDataDirs();
    }

    @Override
    protected void cleanup() {
        PlayerBackpackManager manager = getApplicationContext().getBean(PlayerBackpackManager.class);
        manager.destroy();
        manager.saveAllBackpack(true); // flush before shutdown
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

Takeaways:

1. **Both packages are scanned.** `com.floyd.backpack` holds the plugin beans, `com.floyd.core` the framework beans — omitting either breaks wiring.
2. `cleanup()` runs before the context closes, so `getBean` and data flushing are still safe.
3. The ASCII banner comes from overriding `getBanner()`; the framework logs it line by line.

## Command Organization

Three handlers share the `backpack` root command; the framework merges them:

| Class | Sub-commands | Permission constants |
| --- | --- | --- |
| `BackpackSubCmdHandler` | (root), `open`, `reload`, `help`, `version`, `save-all` | `OPEN_BACKPACK` etc. |
| `BackpackClearCmdHandler` | `clear`, `clear confirm`, `clear cancel` | `CLEAR_BACKPACK` |
| `BackpackUpgradeCmdHandler` | `upgrade`, `set-level` | `UPGRADE_BACKPACK` / `ADMIN_BACKPACK` |

### Root Mapping and Fallback

```java
@SubCommandMapping(commands = {}, permission = PermConstant.OPEN_BACKPACK)
public boolean onRootCmd(CommandSender sender) {
    return onOpenBackpackCmd(sender);   // /backpack behaves like /backpack open
}

@SubCommandMapping(isFallback = true)
public boolean onErrorCmd(CommandSender sender) {
    onShowHelpCmd(sender);              // unknown sub-command prints help
    return false;                       // returning false also lets Bukkit print usage
}
```

Note the difference: `commands = {}` (the default) maps the bare root command, while `isFallback = true` catches unknown sub-commands.

### Multi-segment Paths: A Confirmation Flow

```java
@SubCommandMapping(commands = "clear", permission = PermConstant.CLEAR_BACKPACK)
public boolean onClearBackpackCmd(CommandSender sender) { ... }          // /backpack clear

@SubCommandMapping(commands = {"clear", "confirm"}, permission = ...)
public boolean onClearConfirmCmd(CommandSender sender) { ... }           // /backpack clear confirm

@SubCommandMapping(commands = {"clear", "cancel"}, permission = ...)
public boolean onClearCancelCmd(CommandSender sender) { ... }            // /backpack clear cancel
```

Each array element is one path segment, and tab completion surfaces `confirm` / `cancel` automatically.

### Parameter Binding with a Custom Completer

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

The completer itself is a named `@Component`:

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

::: tip Keep completer names in constants
The project stores bean names in `NamedParameterCompleter.BACKPACK_LEVEL = "backpackLevelParamCompleter"` so annotations never contain raw strings.
:::

## Configuration Layout

Settings are split per business area, one file per concern:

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

They merge into a single `config.yml`:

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

## Message Layout

Messages are split per command, one `I18nMessageHolder` per file:

```java
@Component
public class CommandBackpackClearMsg implements I18nMessageHolder {

    public static final LocaleMessage CLEARED =
            LocaleMessage.of("command.backpack.clear.cleared",
                    "§aCleared §c{0}§a items from your backpack.");

    public static final LocaleMessage CONFIRM_DELETE =
            LocaleMessage.of("command.backpack.clear.confirm-delete",
                    "§eRun §c/backpack clear confirm §eto confirm.");
}
```

Language files ship in `src/main/resources/language/{en,zh_cn,zh_tw}.yml`; on the server they live in `plugins/FloydBackpack/language/`, where admins can edit them directly.

## Reload Chain

The plugin's `reload()` is a good template for a complete reload:

```java
protected synchronized boolean reload() {
    // 1. Config plus every SettingsReloadAware
    settingsReloadManager.reload();
    // 2. Derived state that depends on config
    playerBackpackManager.reloadLevelMapping();
    // 3. Scheduled task periods
    confirmOperationManager.reload();
    playerBackpackManager.reloadAutosaveTask();
    // 4. Logging (easy to forget)
    ConsoleLoggerFactory.reloadFromConfig(
            applicationContext.getBean(PluginSettingsManager.class));
    return true;
}
```

::: warning Do not forget the logging refresh
`PluginSettingsManager.reload()` does **not** refresh log level or the file switch; call `ConsoleLoggerFactory.reloadFromConfig(...)` explicitly.
:::

## Pitfall Log

| Symptom | Root cause | Fix |
| --- | --- | --- |
| NPE in `CommandDispatcher` at startup | `backpack` missing from `plugin.yml` | Declare the root command (with aliases) |
| No command responds | `@ComponentScan` only covered the business package | Add `com.floyd.core` |
| Language edits have no effect | Old `language/*.yml` in the data folder wins over the jar | Overwrite the data folder files or delete them to regenerate |
| `logging.level` changes ignored | `ConsoleLoggerFactory.reloadFromConfig` never called | Add it to the reload flow |
| `NoClassDefFoundError` after upgrading | Framework dependencies not shaded | Add `maven-shade-plugin` |
| `set-level` with an offline player shows no custom message | `Player` conversion fails first and the framework reports it | The framework message is authoritative; the `null` check in the method is only a safety net |

## Reusable Patterns

Directly portable ideas from this project:

1. The main class only wires things: register listeners, create directories, declare the scan scope.
2. Split one root command across several handler classes, one file per business area.
3. Collapse permissions, messages and settings into constants or `@Component` classes, and reference only constants from annotations.
4. Centralize reload in one `reload()` method with a fixed order: config → derived state → scheduled tasks → logging.
5. Flush data in `cleanup()`, because the framework closes the context right after `onDisable`.

## Next Steps

- [Command System](/en/modules/command): the full annotation reference
- [Configuration](/en/guide/configuration): `PluginSettingsHolder` in detail
