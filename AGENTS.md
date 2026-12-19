# AGENTS.md

本文件为在本仓库中工作的 AI 代理提供指引。

## 构建与测试命令

```bash
# 构建
mvn clean package

# 跳过测试打包
mvn clean package -DskipTests

# 安装到本地 Maven 仓库（供 Floyd-Core-demo 等下游工程依赖）
mvn clean install

# 运行全部测试
mvn test

# 运行单个测试类
mvn test -Dtest=TrieCommandCompleterTest

# 运行单个测试方法
mvn test -Dtest=TrieCommandCompleterTest#testMethodName
```

构建要求 **JDK 21+**。若 `JAVA_HOME` 指向低版本 JDK，编译会报「无效的目标发行版: 21」，需临时切换到 21 及以上版本再执行 Maven。

## 项目概览

Floyd-Core 是 **Minecraft 插件开发框架**（库，不是可独立运行的插件），基于 **PaperMC 1.20.6+** 与 **Spring Framework 6.2.7**，使用 Java 21、Maven 3.6+。

## 架构

- **FloydPlugin**（抽象基类）— 继承 `JavaPlugin` 的入口
  - `onEnable()`：初始化 `ConsoleLogger` → 创建 Spring 容器 → 调用 `initialize()`
  - `onDisable()`：调用 `cleanup()` → 关闭 Spring 容器
- **SpringConfig** — 核心 `@Configuration`，开启 AOP 并 `@ComponentScan("com.floyd.core")`
- **CommandDispatcher** — 自动发现 `@SubCommandHandler` Bean 并注册 Bukkit 命令
  - 实现 `BeanPostProcessor` + `SmartInitializingSingleton`
  - 使用 `TrieCommandCompleter` 做带权限过滤的 Tab 补全
- **PermissionAspect** — AspectJ `@Aspect`，拦截 `@RequiredPermission` 方法并自动识别 `Player` 参数
- **I18nSettingManagerImpl** — 按语言分组的配置管理器，支持回退链
  - 扫描 `classpath*:language/*` 与自定义语言目录
- **PluginSettingsManager** — ConfigMe `SettingsManagerImpl` 的封装，带重载监听

### 数据库层

- **DatabaseManager** — HikariCP 连接池（PostgreSQL / SQLite / MySQL），实现 `ConnectionProvider`
- **syntax/** — 轻量 SQL 构建器（`Create` / `Select` / `Insert` / `Update` / `Delete` / `Show` / `Alter`），基于 `Field` 值对象，返回 `Map<String, Field<?>>`
- **orm/** — ORM 层，PO ↔ 表映射，入口为 `SqlSessionFactory`
  - `annotation`：`@Table`、`@Column`、`@Id`、`@Version`、`@Enumerated`、`@Convert`
  - `meta`：`EntityMeta` / `ColumnMeta` / `EntityMetaRegistry`，按类缓存，字段用 `VarHandle` 读写
  - `type`：`TypeHandler` 与内置处理器，保留 SQL `NULL` 语义
  - `dialect`：`SqlDialect`，三种数据库的差异（引号、upsert、生成键、布尔绑定、参数上限）只在这里
  - `query`：`Condition` / `Sort`，列用方法引用（`Entity::getLevel`）表达
  - `sql`：`SqlGenerator`，纯函数生成 SQL，可脱离数据库断言
  - `session`：`SqlSession` / `DefaultSqlSession` / `TransactionTemplate`
  - `id`：`IdGenerator`，内置 UUID 与雪花实现（`ASSIGN_ID` 默认雪花，可经 `OrmOptions#idGenerator` 全局自定义）
  - `mapper`：`RowMapper` / `EntityRowMapper`
  - 主键策略：`AUTO` / `INPUT` / `UUID` / `ASSIGN_ID`
  - 写入：`insert`、`insertIgnore`、`upsert`、`updateById`、`updateSelective`、`batchInsert`
  - 乐观锁：`@Version` 字段使 `updateById` / `updateSelective` 追加 `AND version = ?` 并把版本 +1，冲突返回 0 行；`upsert` 拒绝版本实体
  - 事务：`TransactionTemplate`，按线程绑定，嵌套用 savepoint，异常自动回滚

分期状态与未完成事项见 [TODO.md](TODO.md)。

### 关键注解

- `@SubCommandHandler` — 标记 Spring Bean 为命令处理器
- `@SubCommandMapping` — 映射方法到子命令路径
- `@RequiredPermission` — AOP 校验方法入口权限
- `@SettingsReloadAware` — 配置重载回调接口

### 测试框架

**依赖**：JUnit 5.11.0 + Mockito 5.21.0（无 `spring-test` 模块），surefire 3.2.5，测试期额外依赖 SQLite 驱动与 `slf4j-nop`。

日志完全自带：`com.floyd.core.logging` 实现日志门面，`com.floyd.core.common.util.LogMessageFormatter` 负责 `{}` 占位符格式化（`{}`、`\{}` 转义、数组深打印、末尾 `Throwable` 提取）。**库本身不依赖 slf4j，也不打包任何 binding**。`slf4j-nop` 仅测期使用：HikariCP、paper-api、sqlite 驱动会间接引入 `slf4j-api` 并初始化它，测试环境无绑定时会打印 `Failed to load class org.slf4j.impl.StaticLoggerBinder`。

**两层基类**：

- `BaseTest` — 轻量，`@BeforeAll` 中初始化 `ConsoleLogger`；适用于需要日志的普通单测
- `AbstractSpringTest`（继承 `BaseTest`）— 每个测试类一份 Spring 容器
  - 从 `SpringTestConfig` 创建 `AnnotationConfigApplicationContext`
  - 通过 `mockStatic` 模拟 `FloydPlugin.getPluginDataPath()`
  - 适用于需要 Spring 容器的测试

**基类选择**：

- 既不需要日志也不需要 Spring → 都不继承（如 `TypeConverterTest`）
- 只需要日志 → 继承 `BaseTest`（如 `TrieCommandCompleterTest`、`StrUtilTest`）
- 需要 Spring 容器 → 继承 `AbstractSpringTest`（如 `I18nMessageProviderTest`、`PermissionAspectTest`）

**Mock 方式**：

- `@ExtendWith(MockitoExtension.class)` + `@Mock` 字段 — 实例 Mock
- `mockStatic()` — 静态方法（如 `Bukkit.getPlayer()`、`FloydPlugin.getPluginDataPath()`）

**约定**：

- 类名：`*Test` 后缀
- 方法名：`testXxx_Yyy`（下划线分隔场景变体）
- Bukkit 类型（`CommandSender`、`Player`、`Bukkit`）必须 Mock，测试环境不启动服务端
- 断言失败路径时用 `BaseTest#silently(...)` 包住：生产代码会先打 ERROR 日志再抛异常，不包裹会让绿色构建的输出看起来像挂了
- 测试夹具：内部 `public static` 类，或同包下的 `@Component` 类
- 测试资源：`src/test/resources/config.yml` 放应用配置，`src/test/resources/language/` 放 i18n 文件

**ORM 测试**：

- 纯单测覆盖方言 SQL、元数据、类型处理器、条件渲染、会话绑定（Mock `Connection` / `PreparedStatement` / `ResultSet`）
- 集成测试 `OrmSqliteIntegrationTest` 用临时文件 SQLite 跑真实 SQL，`@TempDir` 隔离，需继承 `BaseTest`（错误路径会走日志）

## 代码规范

所有代码必须遵守，完整说明见 [java-code-style.md](.agents/rules/java-code-style.md)。

- **注释**：所有注释与 Javadoc 一律使用英文
- **花括号**：`if`、`else`、`for`、`while`、`do-while` 必须带 `{}`

## 提交规范

提交信息必须使用**英文**并遵循 conventional commits 格式，完整说明见 [commit-message.md](.agents/rules/commit-message.md)。

## 开发流程

所有功能开发与缺陷修复必须遵循 **TDD**，完整说明见 [test-driven-development.md](.agents/rules/test-driven-development.md)。

- **红**：先写一个会失败的测试
- **绿**：写最少代码让测试通过
- **重构**：保持测试通过的前提下清理代码

## 明确不做

以下是已经讨论并明确排除的方向，不要主动实现，也不要在评审中作为「缺失项」提出：

- **动态表名 / 分库分表**：MC 服务器生态的数据量未到该规模，`@Table` 保持静态表名
- **关联映射**：不做 `@OneToMany` / `@ManyToOne` / 自动 join，需要关联查询时用 `RowMapper` 手写投影
- **无条件 DELETE**：`SqlSession#delete` 拒绝空条件，不允许整表删除
- **重量级 ORM 特性**：不引入 JPA 实现，不做懒加载、一级缓存 / 脏检查，不引入注解处理器生成查询 DSL
- **破坏旧 API**：`syntax/`、`Backup`、`Map<String, Field<?>>` 保持原样，不做破坏性重构
- **新增运行时依赖**：不引入新的运行期依赖；SQLite 驱动仅测试期使用
