# Plugin Lifecycle

`FloydPlugin` extends `JavaPlugin` and splits `onEnable` / `onDisable` into a fixed sequence of steps. You only implement a few abstract methods.

## Enable Sequence

The order in `onEnable()` is deliberate; understanding it prevents "my bean runs before the config is loaded" issues.

| Step | Action | Notes |
| --- | --- | --- |
| 1 | `setPluginInstance(this)` | Double-checked lock into a static field, read by `FloydPlugin.instance()` |
| 2 | `ConsoleLogger.initializeFirst(...)` | Binds the Bukkit logger and the log file `dataFolder/mc-plugin.log` |
| 3 | `initConfig()` | Calls `saveDefaultConfig()` to extract the bundled `config.yml` |
| 4 | `initSpringApplication()` | Swaps the thread context class loader, builds the Spring context, restores it |
| 5 | `PluginSettingsManager.reload()` | Loads `config.yml` and notifies every `SettingsReloadAware` |
| 6 | `ConsoleLoggerFactory.reloadFromConfig(...)` | Applies `logging.file.enable` and `logging.level` |
| 7 | `initialize()` | **Your initialization**, with container and config ready |
| 8 | `printBanner()` | Logs `getBanner()` line by line |
| 9 | Welcome messages | Logs plugin name and author |

::: tip Why step 4 swaps the class loader
Bukkit plugins have their own `PluginClassLoader`. Spring resolves classes with the thread context class loader, so without the temporary swap beans inside the plugin jar cannot be found.
:::

## Disable Sequence

```java
public void onDisable() {
    cleanup();                      // your teardown
    applicationContext.close();     // closes the context, triggers @PreDestroy
    ConsoleLogger.closeFileWriter();// releases the log file handle
}
```

`cleanup()` runs **before** the context closes, so it can still safely use beans and flush data:

```java
@Override
protected void cleanup() {
    PlayerBackpackManager manager = getApplicationContext().getBean(PlayerBackpackManager.class);
    manager.saveAllBackpack(true);
}
```

## Required Methods

| Method | Purpose |
| --- | --- |
| `getPluginName()` | Plugin name used in startup/shutdown logs |
| `initialize()` | Business initialization after enable |
| `cleanup()` | Teardown before disable |

## Optional Hooks

| Method | Default | When to override |
| --- | --- | --- |
| `getCustomConfigClasses()` | empty list | To register your own `@Configuration` classes |
| `getBanner()` | empty string | To print an ASCII-art banner |
| `initConfig()` | `saveDefaultConfig()` | For extra resource extraction |
| `initSpringApplication()` | see step 4 | Rarely; only for custom context creation |

### Banner

```java
@Override
protected String getBanner() {
    return """
             _____ _                _
            |  ___| | _____ _   _  __| |
            | |_  | |/ _ \\ | | |/ _` |
            |  _| | | (_) | |_| | (_| |
            |_|   |_|\\___/ \\__, |\\__,_|
                           |___/
            """;
}
```

The multi-line string is split on `\n` and each line is logged at `INFO`.

## Static Accessors

| Method | Purpose | Notes |
| --- | --- | --- |
| `FloydPlugin.instance()` | Plugin instance | Throws `IllegalStateException` before initialization |
| `FloydPlugin.getPluginDataPath()` | Data folder as `Path` | Calls `instance()` internally |
| `getApplicationContext()` | Spring context | Throws `IllegalStateException` if not ready |

::: warning Single-instance assumption
The plugin instance and the Spring context live in **static fields**. Hot-reloading the plugin in the same JVM (e.g. PlugMan) leaves the old context and stale static state behind; restart the server instead.
:::

## Two Ways to Get a Bean

```java
// 1. Constructor injection (preferred): framework beans are singletons
@Service
public class MyService {
    private final PluginSettingsManager settings;

    public MyService(PluginSettingsManager settings) {
        this.settings = settings;
    }
}

// 2. Manual lookup: only for non-bean code paths
PluginSettingsManager settings =
        FloydPlugin.instance().getApplicationContext().getBean(PluginSettingsManager.class);
```

## Next Steps

- [Spring Integration](/en/guide/spring): what exactly is inside the container
- [Configuration](/en/guide/configuration): how the `config.yml` loaded in step 5 is used
