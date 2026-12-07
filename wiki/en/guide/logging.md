# Logging

The logging module wraps Bukkit's `java.util.logging`, writes to both the console and a file, and supports `{}` placeholders.

## Getting a Logger

```java
private static final Logger logger = ConsoleLoggerFactory.get(MyService.class);
```

`ConsoleLoggerFactory` caches one instance per `Class` in a `ConcurrentHashMap`, so a static constant is safe and idiomatic.

## Methods

| Method | Level | Notes |
| --- | --- | --- |
| `debug(String, Object...)` | DEBUG | Filtered by level; printed at `INFO` with a `[DEBUG]` prefix |
| `info(String, Object...)` | INFO | Regular information |
| `warn(String, Object...)` | WARNING | Warnings |
| `error(String, Object...)` | ERROR | Errors; a trailing `Throwable` prints a stack trace |
| `error(Throwable)` | ERROR | Logs the exception directly |

```java
logger.debug("Loading level mapping for {} entries", count);
logger.info("Player {} upgraded backpack to level {}", player.getName(), level);
logger.warn("Config value missing, fallback to {}", defaultValue);
logger.error("Failed to save backpack of {}", uuid, exception);
```

Placeholders are handled by SLF4J's `MessageFormatter`, so semantics match SLF4J; a trailing `Throwable` is detected as an exception rather than a placeholder argument.

## Dual Output

| Channel | Content |
| --- | --- |
| Console | Through the Bukkit logger, prefixed with `[INFO]` / `[WARN]` / `[ERROR]` / `[DEBUG]` |
| File | `<data folder>/mc-plugin.log`, each line prefixed with `[yyyy-MM-dd HH:mm:ss.SSS]`, appended |

File logging is enabled by default (`logging.file.enable: true`). Exceptions are written with their stack trace.

::: tip Why DEBUG is printed at INFO
Paper's default log level is `INFO`; logging at `Level.FINE` would be dropped entirely. The framework therefore maps levels internally: **whether a message appears is decided by `logging.level`, while the actual print uses `INFO`**.
:::

## Configuration

```yaml
logging:
  file:
    # Enable logging to a file
    enable: true
  # Log level: DEBUG / INFO / WARNING / ERROR
  level: INFO
```

| Level | Message levels emitted |
| --- | --- |
| `DEBUG` | DEBUG, INFO, WARNING, ERROR |
| `INFO` | INFO, WARNING, ERROR |
| `WARNING` | WARNING, ERROR |
| `ERROR` | ERROR only |

## Initialization Order

1. `onEnable` immediately calls `ConsoleLogger.initializeFirst(bukkitLogger, logFile)` so **logging works before config is loaded** (the file channel is not open yet).
2. After config loads, `ConsoleLoggerFactory.reloadFromConfig(settingsManager)` applies `logging.file.enable` and `logging.level`.
3. `onDisable` calls `ConsoleLogger.closeFileWriter()`.

Early messages (context startup, bean creation) therefore appear on the console only — this is expected.

## Reloading

Refresh explicitly after changing logging settings:

```java
pluginSettingsManager.reload();
ConsoleLoggerFactory.reloadFromConfig(pluginSettingsManager);
```

`reloadFromConfig` reopens or closes the file writer and applies the new level to every cached logger.

## Caveats

| Topic | Detail |
| --- | --- |
| File growth | Appended forever with no rotation; set up external rotation for long-running servers |
| Static init | Calling `info()` before `ConsoleLogger.initializeFirst` throws `IllegalStateException`; keep logging calls inside methods |
| Performance | Every write calls `flush()`; avoid high-frequency logging (e.g. per tick) or disable file logging |
