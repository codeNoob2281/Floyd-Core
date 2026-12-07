# 插件生命周期

`FloydPlugin` 继承 `JavaPlugin`，把 `onEnable` / `onDisable` 拆成固定的有序步骤，你只需要实现几个抽象方法。

## 启用流程

`onEnable()` 的执行顺序是刻意设计的，理解它才能避免"Bean 拿到手时配置还没加载"这类时序问题。

| 步骤 | 动作 | 说明 |
| --- | --- | --- |
| 1 | `setPluginInstance(this)` | 双检锁写入静态实例，`FloydPlugin.instance()` 从这里取 |
| 2 | `ConsoleLogger.initializeFirst(...)` | 绑定 Bukkit Logger 与日志文件路径 `dataFolder/mc-plugin.log` |
| 3 | `initConfig()` | 调用 `saveDefaultConfig()`，把 jar 内的 `config.yml` 释放到数据目录 |
| 4 | `initSpringApplication()` | 临时切换线程上下文类加载器，创建 Spring 容器，随后还原 |
| 5 | `PluginSettingsManager.reload()` | 加载 `config.yml`，并通知所有 `SettingsReloadAware` |
| 6 | `ConsoleLoggerFactory.reloadFromConfig(...)` | 应用 `logging.file.enable` 与 `logging.level` |
| 7 | `initialize()` | **你的初始化逻辑**，此时容器与配置都已就绪 |
| 8 | `printBanner()` | 逐行输出 `getBanner()` 的返回值 |
| 9 | 输出欢迎信息 | 打印插件名与作者 |

::: tip 第 4 步为什么要切类加载器
Bukkit 插件有独立的 `PluginClassLoader`。Spring 在创建容器时会用线程上下文类加载器加载类，若不临时切换，插件包里的 Bean 会找不到。
:::

## 停用流程

```java
public void onDisable() {
    cleanup();                      // 你的收尾逻辑
    applicationContext.close();     // 关闭 Spring 容器，触发 @PreDestroy / DisposableBean
    ConsoleLogger.closeFileWriter();// 关闭日志文件句柄
}
```

`cleanup()` 在容器关闭**之前**执行，因此其中仍然可以安全地取用 Bean、保存数据：

```java
@Override
protected void cleanup() {
    PlayerBackpackManager manager = getApplicationContext().getBean(PlayerBackpackManager.class);
    manager.saveAllBackpack(true);
}
```

## 必须实现的方法

| 方法 | 作用 |
| --- | --- |
| `getPluginName()` | 返回插件名，用于启动/关闭时的日志 |
| `initialize()` | 插件启用后的业务初始化 |
| `cleanup()` | 插件停用前的收尾 |

## 可选扩展点

| 方法 | 默认行为 | 何时重写 |
| --- | --- | --- |
| `getCustomConfigClasses()` | 返回空列表 | 需要注册自己的 `@Configuration` 类时 |
| `getBanner()` | 返回空串 | 想打印 ASCII Art 启动横幅时 |
| `initConfig()` | `saveDefaultConfig()` | 需要额外的配置文件释放逻辑时 |
| `initSpringApplication()` | 见上文第 4 步 | 极少数需要定制容器创建的场景 |

### 启动横幅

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

多行字符串会按 `\n` 拆分后逐行 `INFO` 输出。

## 静态入口

| 方法 | 用途 | 注意 |
| --- | --- | --- |
| `FloydPlugin.instance()` | 获取插件实例 | 未初始化时抛 `IllegalStateException` |
| `FloydPlugin.getPluginDataPath()` | 数据目录 `Path` | 内部调用 `instance()` |
| `getApplicationContext()` | 获取 Spring 容器 | 容器未就绪时抛 `IllegalStateException` |

::: warning 单实例假设
插件实例与 Spring 容器都存在**静态字段**里。同一 JVM 内热重载插件（例如 PlugMan）会导致旧容器残留、静态状态错乱，建议重启服务端。
:::

## 取用 Bean 的两种方式

```java
// 1. 构造器注入（推荐）：框架的 Bean 都是单例，Spring 会自动装配
@Service
public class MyService {
    private final PluginSettingsManager settings;

    public MyService(PluginSettingsManager settings) {
        this.settings = settings;
    }
}

// 2. 主动查找：只能用在非 Bean 场景（如 Bukkit 事件监听器的临时对象）
PluginSettingsManager settings =
        FloydPlugin.instance().getApplicationContext().getBean(PluginSettingsManager.class);
```

## 下一步

- [Spring 集成](/guide/spring)：容器里到底有哪些 Bean
- [配置管理](/guide/configuration)：第 5 步加载的 `config.yml` 怎么用
