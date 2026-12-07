# API 索引

按包列出主要类型，仅覆盖对外使用面（`com.floyd.core`）。

## com.floyd.core

| 类型 | 说明 |
| --- | --- |
| `FloydPlugin` | 插件基类：生命周期、容器、静态实例与数据目录 |
| `SpringConfig` | 核心 `@Configuration`：组件扫描 + AOP + 权限切面 |
| `PluginConstants` | 常量（`AUTHOR`） |
| `PluginBizException` | 业务异常（运行时） |

### FloydPlugin

| 成员 | 说明 |
| --- | --- |
| `static FloydPlugin instance()` | 获取插件实例，未初始化抛 `IllegalStateException` |
| `static Path getPluginDataPath()` | 数据目录 |
| `getApplicationContext()` | Spring 容器 |
| `getPluginName()` | 抽象，返回插件名 |
| `initialize()` | 抽象，启用后业务初始化 |
| `cleanup()` | 抽象，停用前收尾 |
| `getCustomConfigClasses()` | 返回自定义 `@Configuration` 类 |
| `getBanner()` | 启动横幅 |
| `initConfig()` / `initSpringApplication()` | 可覆盖的初始化步骤 |

## com.floyd.core.command

| 类型 | 说明 |
| --- | --- |
| `@SubCommandHandler` | 命令处理器标记，声明根命令 |
| `@SubCommandMapping` | 子命令映射 |
| `CommandDispatcher` | 收集处理器并注册到 Bukkit |
| `CommandHandlerAdapter` | 适配器 SPI，支持新的注解风格 |
| `SubCommandHandlerAdapter` | `@SubCommandHandler` 的适配器实现 |
| `CommandHandlerMapping` | 命令映射表接口（`rootCommand()`、`getMethodHandler(args)`） |
| `MergeableCommandHandlerMapping` | 可合并的映射表 |
| `SubCommandHandlerMapping` | 默认实现：Trie + 最长前缀匹配 + fallback |
| `SubCommandMethodHandler` | 单个方法处理器：权限、参数绑定、调用 |
| `SubCommandExecutor` | Bukkit `CommandExecutor` + `TabCompleter` |
| `SubCommandInvokeResult` | 调用结果（`commandValid`） |
| `CommandCompleter` | 补全器基础接口 |
| `PermCheckCommandCompleter` | 带权限过滤的补全器接口 |
| `TrieCommandCompleter` | 基于 Trie 的实现 |
| `CommandDispatcherConfiguration` | 注册分发器与适配器的 `@Configuration` |
| `CommandInvokeException` | 反射调用失败 |

### CommandHandlerMapping

| 方法 | 说明 |
| --- | --- |
| `String rootCommand()` | 根命令名 |
| `SubCommandMethodHandler getMethodHandler(String[] args)` | 最长前缀匹配，返回 `null` 表示无匹配 |
| `PermCheckCommandCompleter getCommandCompleter()` | 补全器 |

## com.floyd.core.command.param

| 类型 | 说明 |
| --- | --- |
| `@SubCommandParam` | 参数绑定注解 |
| `@SubCommandBody` | POJO 绑定注解 |
| `ParameterResolver` | 启动期解析方法参数 → `ParameterBinding` 列表 |
| `ParameterBinding` | 绑定元数据（`BindingType`：`SENDER` / `RAW_ARGS` / `SINGLE_PARAM` / `BODY`） |
| `ParameterBindingException` | 绑定失败 |
| `ParameterCompleter` | 参数补全器接口（`complete(sender, partial)`） |
| `ParameterCompleterFactory` | 按 Bean 名创建补全器；常量 `ONLINE_PLAYERS`、`OFFLINE_PLAYERS` |
| `OnlinePlayersParameterCompleter` | 在线玩家补全 |
| `OfflinePlayersParameterCompleter` | 离线玩家补全 |

## com.floyd.core.permission

| 类型 | 说明 |
| --- | --- |
| `@RequiredPermission` | 方法级权限注解 |
| `PermissionAspect` | AspectJ 切面实现 |
| `PermissionUtil` | `hasPermission(sender, perm)`，空权限放行 |

## com.floyd.core.settings

| 类型 | 说明 |
| --- | --- |
| `PluginSettingsHolder` | 配置项持有者标记（继承 ConfigMe `SettingsHolder`） |
| `PluginSettingsManager` | `SettingsManagerImpl` 子类，`reload()` 后通知监听者 |
| `SettingsReloadAware` | 重载回调接口 |
| `SettingConfiguration` | 绑定 `<数据目录>/config.yml` |
| `LoggingSettings` | `logging.file.enable`、`logging.level` |
| `I18nSettings` | `i18n.locale` |

## com.floyd.core.i18n

| 类型 | 说明 |
| --- | --- |
| `I18nMessageHolder` | 消息持有者标记 |
| `LocaleMessage` | 消息属性，`of(path, default)`、`content(args)` |
| `I18nMessageProvider` | 消息提供者接口 |
| `DefaultI18nMessageProvider` | 默认实现，持有当前 locale |
| `I18nSettingManager` | `getSettingsManager(locale)`、`reload(locale)`、`reloadAll()` |
| `I18nSettingManagerImpl` | 扫描 `classpath*:language/*` 与数据目录 |
| `I18nConfiguration` | 注册 i18n Bean 并注入 `LocaleMessage` |

## com.floyd.core.logging

| 类型 | 说明 |
| --- | --- |
| `Logger` | `debug` / `info` / `warn` / `error` |
| `ConsoleLogger` | 控制台 + 文件双通道实现 |
| `ConsoleLoggerFactory` | 按类缓存 Logger，`reloadFromConfig(settings)` |
| `LogLevel` | `DEBUG` / `INFO` / `WARNING` / `ERROR` |

## com.floyd.core.database

| 类型 | 说明 |
| --- | --- |
| `DatabaseManager` | HikariCP 连接池，静态 `instance` |
| `DatabaseType` | `PGSQL` / `MYSQL` / `SQLITE` |
| `Backup` | `exportCsv(...)` / `importCsv(...)` |
| `syntax.Syntax` | `getSql()` |
| `syntax.table.Create` / `Column` | 建表 |
| `syntax.Select` / `Insert` / `Update` / `Delete` | 增删改查 |
| `syntax.show.Show` / `Tables` / `Columns` | 结构查询 |
| `syntax.alter.Alter` / `Add` / `Drop` | 结构变更 |
| `fields.Field` + `FieldString` / `FieldInteger` / `FieldLong` / `FieldFloat` / `FieldBoolean` / `FieldTimestamp` | 列定义与值载体 |

### DatabaseManager

| 方法 | 说明 |
| --- | --- |
| `new DatabaseManager(plugin, type, host, port, name, user, pass)` | 构造并设置连接池（10 连接） |
| `set(type, host, port, name, user, pass, poolSize)` | 重新配置 |
| `getConnection()` | 取连接，首次自动建池 |
| `reconnect()` / `close()` | 重建 / 关闭 |
| `getType()` | 当前方言 |

## com.floyd.core.inventory

| 类型 | 说明 |
| --- | --- |
| `ItemStackSerializer` | `serialize` / `deserialize` |
| `BukkitItemStackSerializer` | Base64 + `serializeAsBytes` |
| `ItemStackSerializeException` / `ItemStackDeserializeException` | 序列化异常 |

## com.floyd.core.common

| 包 | 类型 |
| --- | --- |
| `convert` | `TypeConverter`、`TypeConvertProvider`、`DefaultTypeConvertProvider`、`TypeConversionException` |
| `collection` | `Trie`、`TrieNode` |
| `util` | `StrUtil`、`FileUtil`、`DateUtil` |

## com.floyd.core.convert

| 类型 | 说明 |
| --- | --- |
| `TypeConvertConfiguration` | 容器启动后注册所有 `TypeConvertProvider` Bean |
| `PlayerTypeConvertProvider` | `String → Player`，`Bukkit.getPlayer(name)` |
