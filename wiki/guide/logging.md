# 日志系统

日志模块把 Bukkit 的 `java.util.logging` 包了一层，同时写入控制台和文件，并支持 `{}` 占位符。

## 获取 Logger

```java
private static final Logger logger = ConsoleLoggerFactory.get(MyService.class);
```

`ConsoleLoggerFactory` 按 `Class` 缓存实例（`ConcurrentHashMap`），同一个类拿到的永远是同一个 Logger，可以安全地存成静态常量。

## 方法

| 方法 | 级别 | 说明 |
| --- | --- | --- |
| `debug(String, Object...)` | DEBUG | 受级别控制；实际以 `INFO` 输出并加 `[DEBUG]` 前缀 |
| `info(String, Object...)` | INFO | 常规信息 |
| `warn(String, Object...)` | WARNING | 警告 |
| `error(String, Object...)` | ERROR | 错误，最后一个参数若为 `Throwable` 会打印堆栈 |
| `error(Throwable)` | ERROR | 直接打印异常 |

```java
logger.debug("Loading level mapping for {} entries", count);
logger.info("Player {} upgraded backpack to level {}", player.getName(), level);
logger.warn("Config value missing, fallback to {}", defaultValue);
logger.error("Failed to save backpack of {}", uuid, exception);
```

占位符由 SLF4J 的 `MessageFormatter` 处理，与 SLF4J 语义一致；最后一个参数是 `Throwable` 时自动识别为异常而不是占位符参数。

## 双通道输出

| 通道 | 内容 |
| --- | --- |
| 控制台 | 经 Bukkit Logger 输出，带 `[INFO]` / `[WARN]` / `[ERROR]` / `[DEBUG]` 前缀 |
| 文件 | `<数据目录>/mc-plugin.log`，每行前缀 `[yyyy-MM-dd HH:mm:ss.SSS]`，追加写入 |

文件通道默认开启（`logging.file.enable: true`）。异常会连同堆栈一起写入文件。

::: tip 为什么 DEBUG 用 INFO 级别打印
Paper 的默认日志级别是 `INFO`，若真的用 `Level.FINE` 输出，服务端会直接吞掉。所以框架在内部做了级别映射：**是否输出由 `logging.level` 决定，实际打印用 `INFO`**。
:::

## 配置

```yaml
logging:
  file:
    # Enable logging to a file
    enable: true
  # Log level: DEBUG / INFO / WARNING / ERROR
  level: INFO
```

| 级别 | 输出的消息级别 |
| --- | --- |
| `DEBUG` | DEBUG、INFO、WARNING、ERROR |
| `INFO` | INFO、WARNING、ERROR |
| `WARNING` | WARNING、ERROR |
| `ERROR` | 仅 ERROR |

## 初始化时序

1. `onEnable` 一开始就调用 `ConsoleLogger.initializeFirst(bukkitLogger, logFile)`，保证**配置尚未加载时也能打日志**（此时文件通道还没开）。
2. 配置加载完成后，`ConsoleLoggerFactory.reloadFromConfig(settingsManager)` 应用 `logging.file.enable` 与 `logging.level`。
3. `onDisable` 调用 `ConsoleLogger.closeFileWriter()` 关闭文件句柄。

因此早期日志（Spring 容器启动、Bean 创建）只会出现在控制台，这是预期行为。

## 重载

日志配置变更后需要显式刷新一次：

```java
pluginSettingsManager.reload();
ConsoleLoggerFactory.reloadFromConfig(pluginSettingsManager);
```

`reloadFromConfig` 会重开/关闭文件写入器，并把新的级别应用到所有已缓存的 Logger。

## 注意事项

| 事项 | 说明 |
| --- | --- |
| 文件增长 | 日志为追加写入且不自动滚动，长期运行请自行配置外部轮转 |
| 静态初始化 | 在 `ConsoleLogger.initializeFirst` 之前调用 `info()` 会抛 `IllegalStateException`；类静态字段里的日志调用应放在方法内 |
| 性能 | 每次写文件都会 `flush()`，高频日志（如每 tick）请改用 `debug` 并关闭文件日志 |
