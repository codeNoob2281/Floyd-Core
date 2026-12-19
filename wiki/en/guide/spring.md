# Spring Integration

The container is a plain `AnnotationConfigApplicationContext` — no custom `ApplicationContext` implementation and no extra lifecycle magic. Standard Spring knowledge applies unchanged.

## How the Context Is Created

```java
protected void initSpringApplication() {
    ClassLoader oriClassLoader = Thread.currentThread().getContextClassLoader();
    Thread.currentThread().setContextClassLoader(getClassLoader());
    try {
        List<Class<?>> configs = new ArrayList<>();
        configs.add(SpringConfig.class);          // framework configuration
        configs.addAll(getCustomConfigClasses()); // your configuration
        applicationContext = new AnnotationConfigApplicationContext(configs.toArray(new Class<?>[0]));
    } finally {
        Thread.currentThread().setContextClassLoader(oriClassLoader);
    }
}
```

## What SpringConfig Does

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

Three things matter:

1. `@ComponentScan` has no `basePackages`, so it scans `com.floyd.core` only — **the framework beans are active only if your configuration class also scans `com.floyd.core`**.
2. `@EnableAspectJAutoProxy(proxyTargetClass = true)` uses CGLIB proxies, which is what lets `@RequiredPermission` intercept methods.
3. `exposeProxy = true` allows `AopContext.currentProxy()` from inside a bean.

## Recommended Configuration Class

```java
@Configuration
@ComponentScan(basePackages = {"com.example.myplugin", "com.floyd.core"})
public class SpringApplication {
}
```

An empty class is enough if you need no custom beans. Objects that cannot be auto-constructed are added with `@Bean`:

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

## Beans Provided by the Framework

Once `com.floyd.core` is scanned, these beans are available for injection.

| Bean | Type | Purpose |
| --- | --- | --- |
| `pluginSettingsManager` | `PluginSettingsManager` | Reads `config.yml`, triggers reloads |
| `i18nSettingManager` | `I18nSettingManager` | Per-locale settings managers |
| `i18nMessageProvider` | `DefaultI18nMessageProvider` | Resolves messages for the current locale |
| `permissionAspect` | `PermissionAspect` | Aspect for `@RequiredPermission` |
| `commandDispatcher` | `CommandDispatcher` | Collects handlers and registers Bukkit commands |
| `subCommandHandlerAdapter` | `SubCommandHandlerAdapter` | Parses `@SubCommandHandler` |
| `parameterCompleterFactory` | `ParameterCompleterFactory` | Resolves completers by bean name |
| `OnlinePlayersParameterCompleter` | `ParameterCompleter` | Online player names |
| `OfflinePlayersParameterCompleter` | `ParameterCompleter` | Offline player names |
| `playerTypeConvertProvider` | `TypeConvertProvider` | `String` → `Player` conversion |

In addition, every `@Component` implementing `PluginSettingsHolder` or `I18nMessageHolder` is collected — see [Configuration](/en/guide/configuration) and [Internationalization](/en/guide/i18n).

With `@EnableDatabase`, `FloydDatabaseConfiguration` additionally provides `databaseManager`, `floydTypeHandlerRegistry`, `floydEntityMetaRegistry`, `floydSqlDialect`, `sqlSessionFactory` and `transactionTemplate` (wired only when the annotation is present; otherwise no pool is created) — see [Database](/en/modules/database/connection).

## Dependency Injection

Constructor injection is the preferred style; the framework itself uses it exclusively:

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

Field injection works too (`@Autowired`), and is convenient with `@Lazy` to break cycles:

```java
@Autowired
@Lazy
List<SettingsReloadAware> settingsReloadListeners;
```

## Handing Beans to Bukkit

Spring only manages beans; Bukkit still needs explicit registration. The usual place is `initialize()`:

```java
@Override
protected void initialize() {
    BackpackEventListener listener = getApplicationContext().getBean(BackpackEventListener.class);
    Bukkit.getPluginManager().registerEvents(listener, this);
}
```

::: tip Why listeners are not auto-registered
The framework does not scan the `Listener` interface: registration timing, priority and the owning plugin are business decisions, and auto-registration tends to cause duplicates.
:::

## Caveats

| Topic | Detail |
| --- | --- |
| Proxy limits | `proxyTargetClass = true` means CGLIB; `final` classes and methods cannot be enhanced |
| Self-invocation | In-class calls bypass the proxy, so `@RequiredPermission` will not fire; inject yourself or use `AopContext` |
| Scope | Singleton by default. Keep player state in business objects, not in `@Component` fields |
| Circular deps | Constructor cycles fail at startup; use `@Lazy` or refactor |
| Shutdown | `onDisable` closes the context; do not rely on Bukkit world state inside `@PreDestroy` |

## Next Steps

- [Configuration](/en/guide/configuration): using `PluginSettingsManager`
- [Permission System](/en/modules/permission): how the aspect behaves
