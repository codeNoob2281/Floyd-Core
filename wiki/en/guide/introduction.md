# Introduction

**Floyd-Core** is a development framework for Minecraft server plugins — a library, not a standalone plugin. It takes the parts of Bukkit/Paper plugin work that are most repetitive and most error-prone, and hands them to annotations and the Spring container:

- Command registration and multi-level sub-command dispatch
- Tab completion (permission filtered, with per-parameter completers)
- Method-level permission checks
- Type-safe configuration on top of ConfigMe
- Localized messages with a fallback chain
- Dual-channel logging (console + file)
- HikariCP connection pool, lightweight SQL builders and an ORM (entity mapping / lambda conditions / transactions / optimistic locking)
- ItemStack serialization

## Tech Stack

| Component | Version | Notes |
| --- | --- | --- |
| Java | 21 | Uses records, switch patterns, `List.getFirst()`, etc. |
| PaperMC API | 1.20.6+ | `provided` at compile time |
| Spring Framework | 6.2.7 | `spring-context` + `spring-aop` |
| AspectJ Weaver | 1.9.7 | Powers `@RequiredPermission` |
| ConfigMe | 1.4.1 | Declarative config and language files |
| HikariCP | 5.1.0 | Connection pool |
| Lombok | 1.18.30 | Compile time only |
| JUnit 5 / Mockito | 5.11.0 / 5.21.0 | Testing |

## Capabilities

| Capability | Entry point | Docs |
| --- | --- | --- |
| Plugin base class and lifecycle | `FloydPlugin` | [Plugin Lifecycle](/en/guide/lifecycle) |
| Spring container wiring | `SpringConfig`, `getCustomConfigClasses()` | [Spring Integration](/en/guide/spring) |
| Declarative commands | `@SubCommandHandler`, `@SubCommandMapping` | [Command System](/en/modules/command) |
| Method permissions | `@RequiredPermission` | [Permission System](/en/modules/permission) |
| Type-safe config | `PluginSettingsHolder`, `PluginSettingsManager` | [Configuration](/en/guide/configuration) |
| Localized messages | `I18nMessageHolder`, `LocaleMessage` | [Internationalization](/en/guide/i18n) |
| Logging | `ConsoleLoggerFactory`, `Logger` | [Logging](/en/guide/logging) |
| Database & ORM | `DatabaseManager`, SQL builders, `SqlSessionFactory` / `SqlSession` / `TransactionTemplate` | [Database](/en/modules/database/) |
| Item serialization | `ItemStackSerializer` | [Item Serialization](/en/modules/inventory) |
| Utilities | `StrUtil`, `FileUtil`, `DateUtil`, `Trie`, `TypeConverter` | [Utilities & Type Conversion](/en/modules/common) |

## Design Conventions

The framework is deliberately thin: it provides conventions, never business logic. Adopting it means accepting these conventions:

1. **Everything is a bean.** Command handlers, settings holders, message holders and completers must be Spring beans discovered by `@ComponentScan`.
2. **Annotations over manual registration.** If an annotation can express it, there is no imperative `register(...)` API for it.
3. **Static accessors are for cross-layer access only.** `FloydPlugin.instance()`, `ConsoleLoggerFactory.get()` and `DatabaseManager.instance` exist for places where injection is impossible; prefer constructor injection in business code.
4. **A single database instance.** `DatabaseManager` keeps its instance in a static field and the SQL builders use it to pick a dialect, so one plugin uses one connection configuration at a time.

## Versions and Compatibility

- Current version: {{version}}
- Minimum server: PaperMC 1.20.6 (`paper-api:1.20.6-R0.1-SNAPSHOT`)
- Build tooling: Maven 3.6+, JDK 21

::: warning Regarding 1.21 servers
The framework compiles against `paper-api 1.20.6`, but the artifacts run fine on 1.21.x (a real project, Floyd-Backpack, runs on 1.21.11). If your plugin needs 1.21-only APIs, declare a newer `paper-api` in your own `pom.xml`.
:::

## Next Steps

- Want to run something now: [Installation](/en/guide/installation)
- Want the internals: [Plugin Lifecycle](/en/guide/lifecycle)
- Want a real-world example: [Floyd-Backpack Walkthrough](/en/example/floyd-backpack)
