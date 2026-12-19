# 项目简介

**Floyd-Core** 是一个面向 Minecraft 服务端插件的开发框架（一个库，而不是可独立运行的插件）。它把 Bukkit/Paper 插件里那些重复度最高、最容易写错的部分抽出来，交给注解和 Spring 容器处理：

- 命令注册与多级子命令分发
- Tab 补全（含权限过滤与参数级补全）
- 方法级权限校验
- 基于 ConfigMe 的类型安全配置
- 多语言消息与回退链
- 双通道日志（控制台 + 文件）
- HikariCP 连接池、轻量 SQL 构建器与 ORM（实体映射 / 条件查询 / 事务 / 乐观锁）
- ItemStack 序列化

## 技术栈

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| Java | 21 | 使用 record、switch 模式匹配、`List.getFirst()` 等新特性 |
| PaperMC API | 1.20.6+ | 编译期 provided |
| Spring Framework | 6.2.7 | `spring-context` + `spring-aop` |
| AspectJ Weaver | 1.9.7 | `@RequiredPermission` 的 AOP 实现 |
| ConfigMe | 1.4.1 | 配置与语言文件的声明式管理 |
| HikariCP | 5.1.0 | 数据库连接池 |
| Lombok | 1.18.30 | 仅编译期使用 |
| JUnit 5 / Mockito | 5.11.0 / 5.21.0 | 测试 |

## 能力一览

| 能力 | 入口 | 文档 |
| --- | --- | --- |
| 插件基类与生命周期 | `FloydPlugin` | [插件生命周期](/guide/lifecycle) |
| Spring 容器装配 | `SpringConfig`、`getCustomConfigClasses()` | [Spring 集成](/guide/spring) |
| 声明式命令 | `@SubCommandHandler`、`@SubCommandMapping` | [命令系统](/modules/command) |
| 方法级权限 | `@RequiredPermission` | [权限系统](/modules/permission) |
| 类型安全配置 | `PluginSettingsHolder`、`PluginSettingsManager` | [配置管理](/guide/configuration) |
| 多语言消息 | `I18nMessageHolder`、`LocaleMessage` | [国际化](/guide/i18n) |
| 日志 | `ConsoleLoggerFactory`、`Logger` | [日志系统](/guide/logging) |
| 数据库与 ORM | `DatabaseManager`、SQL 构建器、`SqlSessionFactory` / `SqlSession` / `TransactionTemplate` | [数据库](/modules/database/) |
| 物品序列化 | `ItemStackSerializer` | [物品序列化](/modules/inventory) |
| 工具类 | `StrUtil`、`FileUtil`、`DateUtil`、`Trie`、`TypeConverter` | [工具与类型转换](/modules/common) |

## 设计约定

框架刻意保持"薄"，只做约定、不做业务，使用时需要接受以下约定：

1. **一切皆 Bean**。命令处理器、配置项持有者、语言消息持有者、补全器都必须是 Spring Bean，框架靠 `@ComponentScan` 找到它们。
2. **注解驱动优先于手写注册**。能用一个注解表达的东西，就不提供 `register(...)` 之类的命令式 API。
3. **静态入口只用于跨层取用**。`FloydPlugin.instance()`、`ConsoleLoggerFactory.get()`、`DatabaseManager.instance` 是给无法注入的场景准备的，业务代码优先用构造器注入。
4. **单个数据库实例**。`DatabaseManager` 以静态字段保存当前实例，SQL 构建器依赖它判断方言，因此一个插件同一时间只使用一套数据库连接配置。

## 版本与兼容性

- 当前版本：{{version}}
- 最低服务端：PaperMC 1.20.6（`paper-api:1.20.6-R0.1-SNAPSHOT`）
- 构建工具：Maven 3.6+、JDK 21

::: warning 关于 1.21 服务端
框架使用 `paper-api 1.20.6` 编译，但产物在 1.21.x 上可正常运行（实际项目如 Floyd-Backpack 使用 1.21.11）。若你的插件依赖 1.21 新增 API，请在插件自身 `pom.xml` 中显式引入更高版本的 `paper-api`。
:::

## 下一步

- 想立刻跑起来：[安装与快速开始](/guide/installation)
- 想理解内部机制：[插件生命周期](/guide/lifecycle)
- 想看真实项目怎么用：[Floyd-Backpack 剖析](/example/floyd-backpack)
