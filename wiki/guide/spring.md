# Spring 集成

Floyd-Core 的容器是一套标准的 `AnnotationConfigApplicationContext`，没有自定义 `ApplicationContext` 实现，也没有额外的生命周期魔法。这意味着 Spring 的常规知识在这里全部适用。

## 容器是怎么创建的

```java
protected void initSpringApplication() {
    ClassLoader oriClassLoader = Thread.currentThread().getContextClassLoader();
    Thread.currentThread().setContextClassLoader(getClassLoader());
    try {
        List<Class<?>> configs = new ArrayList<>();
        configs.add(SpringConfig.class);          // 框架自己的配置
        configs.addAll(getCustomConfigClasses()); // 你的配置
        applicationContext = new AnnotationConfigApplicationContext(configs.toArray(new Class<?>[0]));
    } finally {
        Thread.currentThread().setContextClassLoader(oriClassLoader);
    }
}
```

## SpringConfig 做了什么

```java
@Configuration
@ComponentScan
@EnableAspectJAutoProxy(exposeProxy = true, proxyTargetClass = true)
public class SpringConfig {

    @Bean
    PermissionAspect permissionAspect() {
        return new PermissionAspect();
    }
}
```

三个要点：

1. `@ComponentScan` 没有指定 `basePackages`，默认扫描 `com.floyd.core` —— 所以**框架的 Bean 只有在你的配置类也扫描 `com.floyd.core` 时才会全部生效**。
2. `@EnableAspectJAutoProxy(proxyTargetClass = true)` 使用 CGLIB 代理，`@RequiredPermission` 才能拦截到方法。
3. `exposeProxy = true` 允许在 Bean 内部通过 `AopContext.currentProxy()` 取到代理对象。

## 推荐的配置类

```java
@Configuration
@ComponentScan(basePackages = {"com.example.myplugin", "com.floyd.core"})
public class SpringApplication {
}
```

如果插件不需要任何自定义 Bean，这个空配置类就够了；需要手工构造的对象用 `@Bean` 补充：

```java
@Configuration
public class EventRegistry {

    @Bean
    BackpackEventListener backpackEventListener(PlayerBackpackManager manager,
                                                PluginSettingsManager settings) {
        return new BackpackEventListener(manager, settings);
    }
}
```

## 框架提供的 Bean

以下 Bean 在扫描到 `com.floyd.core` 后自动可用，直接注入即可。

| Bean | 类型 | 用途 |
| --- | --- | --- |
| `pluginSettingsManager` | `PluginSettingsManager` | 读取 `config.yml`，触发重载 |
| `i18nSettingManager` | `I18nSettingManager` | 按 locale 管理语言配置 |
| `i18nMessageProvider` | `DefaultI18nMessageProvider` | 取当前 locale 的消息 |
| `permissionAspect` | `PermissionAspect` | `@RequiredPermission` 的切面 |
| `commandDispatcher` | `CommandDispatcher` | 收集命令处理器并注册到 Bukkit |
| `subCommandHandlerAdapter` | `SubCommandHandlerAdapter` | 解析 `@SubCommandHandler` |
| `parameterCompleterFactory` | `ParameterCompleterFactory` | 按 Bean 名创建补全器 |
| `OnlinePlayersParameterCompleter` | `ParameterCompleter` | 在线玩家补全 |
| `OfflinePlayersParameterCompleter` | `ParameterCompleter` | 离线玩家补全 |
| `playerTypeConvertProvider` | `TypeConvertProvider` | 命令参数 → `Player` 转换 |

此外，所有 `PluginSettingsHolder` / `I18nMessageHolder` 的 `@Component` 实现也会被收集，见[配置管理](/guide/configuration)与[国际化](/guide/i18n)。

标注 `@EnableDatabase` 时，`FloydDatabaseConfiguration` 会额外提供 `databaseManager`、`floydTypeHandlerRegistry`、`floydEntityMetaRegistry`、`floydSqlDialect`、`sqlSessionFactory`、`transactionTemplate`（仅在启用时装配，未标注则完全不建池），详见[数据库](/modules/database/connection)。

## 依赖注入

构造器注入是首选写法，框架自身的 Bean 也全部使用它：

```java
@SubCommandHandler(rootCommand = "backpack")
public class BackpackUpgradeCmdHandler {

    private final PlayerBackpackManager playerBackpackManager;
    private final PluginSettingsManager pluginSettingsManager;

    protected BackpackUpgradeCmdHandler(PlayerBackpackManager playerBackpackManager,
                                        PluginSettingsManager pluginSettingsManager) {
        this.playerBackpackManager = playerBackpackManager;
        this.pluginSettingsManager = pluginSettingsManager;
    }
}
```

字段注入同样可用（`@Autowired`），在需要 `@Lazy` 断环时更方便：

```java
@Autowired
@Lazy
List<SettingsReloadAware> settingsReloadListeners;
```

## 与 Bukkit 的衔接

Spring 只管理 Bean，Bukkit 侧仍要显式注册。典型做法是在 `initialize()` 里把 Bean 交给 Bukkit：

```java
@Override
protected void initialize() {
    BackpackEventListener listener = getApplicationContext().getBean(BackpackEventListener.class);
    Bukkit.getPluginManager().registerEvents(listener, this);
}
```

::: tip 为什么不自动注册监听器
框架不扫描 `Listener` 接口：事件监听器的注册时机、优先级、`plugin` 参数都需要业务决定，自动注册反而容易造成重复注册。
:::

## 注意事项

| 事项 | 说明 |
| --- | --- |
| 代理限制 | `proxyTargetClass = true` 使用 CGLIB，`final` 类与 `final` 方法无法被增强 |
| 自调用失效 | 同类内部方法调用不走代理，`@RequiredPermission` 不会触发；需要时注入自身或用 `AopContext` |
| 作用域 | 默认单例。玩家状态请放在业务对象里，不要把可变数据塞进 `@Component` 的字段 |
| 循环依赖 | 构造器注入的循环依赖会启动失败，用 `@Lazy` 或重构依赖关系 |
| 关闭顺序 | `onDisable` 会 `close()` 容器，`@PreDestroy` 里不要依赖 Bukkit 世界状态（此时可能已卸载） |

## 下一步

- [配置管理](/guide/configuration)：`PluginSettingsManager` 的用法
- [权限系统](/modules/permission)：AOP 切面的行为细节
