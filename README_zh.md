# Floyd-Core

[![Java](https://img.shields.io/badge/Java-21-blue.svg)](https://openjdk.java.net/)
[![Maven](https://img.shields.io/badge/Maven-3.6+-red.svg)](https://maven.apache.org/)
[![PaperMC](https://img.shields.io/badge/PaperMC-1.20.6-green.svg)](https://papermc.io/)
[![JitPack](https://jitpack.io/v/codeNoob2281/Floyd-Core.svg)](https://jitpack.io/#codeNoob2281/Floyd-Core)
[![License](https://img.shields.io/badge/License-GPL%203.0-blue.svg)](LICENSE)

---

**🌐 Language / 语言**:
[English](README.md) | [简体中文](README_zh.md)

---

基于 Spring Framework 6 的 PaperMC 插件开发框架。命令、权限、配置、国际化、数据库都由注解驱动接好，
插件只需要写几个 Bean，不必再堆样板代码。

**📖 完整文档：<https://codeNoob2281.github.io/Floyd-Core/>** · [English docs](https://codeNoob2281.github.io/Floyd-Core/en/)

## ✨ 特性

- 🍃 **核心很小** — 十几个类，读一遍源码就能上手
- 🌱 **原生 Spring** — 就是普通的 `@Service` / `@Component`，依赖注入与 AOP 直接可用
- ⌨️ **声明式命令** — `@SubCommandHandler` + `@SubCommandMapping` 自动完成注册、参数绑定与 Tab 补全
- 🔒 **注解式权限** — `@RequiredPermission` 由 AspectJ 切面拦截，自动识别 `Player` 参数
- 🌍 **内置国际化** — 语言文件可放 jar 内或数据目录，按 locale 逐级回退
- 🗄️ **数据库与序列化** — HikariCP 连接池 + 轻量 SQL 构建器；ItemStack ⇄ Base64

## 📋 环境要求

| 项目 | 要求 |
| --- | --- |
| Java | 21 或更高 |
| Maven | 3.6 或更高 |
| 服务端 | PaperMC 1.20.6 或更高 |

## 📦 引入依赖

JitPack 直接从本仓库源码构建，公开仓库免认证。

**Maven** —— 加到 `pom.xml`：

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.codeNoob2281</groupId>
    <artifactId>Floyd-Core</artifactId>
    <version>1.0.6</version>
</dependency>
```

**Gradle** —— 加到 `build.gradle`：

```groovy
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.codeNoob2281:Floyd-Core:1.0.6'
}
```

> ⚠️ 这是 JitPack 的坐标，不是本项目 `pom.xml` 里的那一套：`artifactId` 是仓库名 `Floyd-Core`（大小写敏感），
> `version` 是不带 `v` 的发布版本号。顶部徽章显示的就是最新版本。

Floyd-Core 是**库**：你的插件需要自己 shade Spring、AspectJ、HikariCP、ConfigMe。
GitHub Packages、从源码安装以及 `maven-shade-plugin` 的配置见
[安装与快速开始](https://codeNoob2281.github.io/Floyd-Core/guide/installation)。

## 📚 文档

- **指南** — [项目简介](https://codeNoob2281.github.io/Floyd-Core/guide/introduction) ·
  [安装与快速开始](https://codeNoob2281.github.io/Floyd-Core/guide/installation) ·
  [插件生命周期](https://codeNoob2281.github.io/Floyd-Core/guide/lifecycle) ·
  [Spring 集成](https://codeNoob2281.github.io/Floyd-Core/guide/spring) ·
  [配置管理](https://codeNoob2281.github.io/Floyd-Core/guide/configuration) ·
  [国际化](https://codeNoob2281.github.io/Floyd-Core/guide/i18n) ·
  [日志系统](https://codeNoob2281.github.io/Floyd-Core/guide/logging) ·
  [构建与测试](https://codeNoob2281.github.io/Floyd-Core/guide/testing)
- **模块** — [命令系统](https://codeNoob2281.github.io/Floyd-Core/modules/command) ·
  [权限系统](https://codeNoob2281.github.io/Floyd-Core/modules/permission) ·
  [数据库](https://codeNoob2281.github.io/Floyd-Core/modules/database/) ·
  [物品序列化](https://codeNoob2281.github.io/Floyd-Core/modules/inventory) ·
  [工具与类型转换](https://codeNoob2281.github.io/Floyd-Core/modules/common)
- **更多** — [实战剖析](https://codeNoob2281.github.io/Floyd-Core/example/floyd-backpack) ·
  [注解速查](https://codeNoob2281.github.io/Floyd-Core/reference/annotations) ·
  [API 索引](https://codeNoob2281.github.io/Floyd-Core/reference/api)

## 🔨 构建与测试

```bash
mvn clean package          # 产物：target/floyd-core-{version}.jar
mvn clean package -DskipTests
mvn test
```

文档站源码在 `wiki/`，基于 VitePress 构建 —— 见 [wiki/README.md](wiki/README.md)。

## 👨‍💻 作者

- **floyd** ([codeNoob2281](https://github.com/codeNoob2281))

## 📄 许可证

GPL-3.0，详见 [LICENSE](LICENSE)。API 可能随版本变动，生产环境请锁定版本。
