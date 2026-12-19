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

A plugin development framework for PaperMC servers built on Spring Framework 6. Commands, permissions,
configuration, i18n and database access are wired up through annotations, so a plugin stays a handful of
beans instead of boilerplate.

**📖 Full documentation: <https://codeNoob2281.github.io/Floyd-Core/en/>** · [简体中文文档](https://codeNoob2281.github.io/Floyd-Core/)

## ✨ Highlights

- 🍃 **Small core** — a dozen classes you can read in one sitting
- 🌱 **Spring native** — plain `@Service` / `@Component` beans, dependency injection and AOP included
- ⌨️ **Declarative commands** — `@SubCommandHandler` + `@SubCommandMapping` handle registration, argument binding and tab completion
- 🔒 **Annotation permissions** — `@RequiredPermission` is enforced by an AspectJ aspect, `Player` arguments detected automatically
- 🌍 **i18n built in** — locale files from the jar or the data folder, with fallback chains
- 🗄️ **Database & serialization** — HikariCP pool plus a lightweight SQL builder; ItemStack ⇄ Base64

## 📋 Requirements

| Item | Requirement |
| --- | --- |
| Java | 21 or higher |
| Maven | 3.6 or higher |
| Server | PaperMC 1.20.6 or higher |

## 📦 Install

JitPack builds the library straight from this repository — public, no authentication needed.

**Maven** — add to `pom.xml`:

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

**Gradle** — add to `build.gradle`:

```groovy
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.codeNoob2281:Floyd-Core:1.0.6'
}
```

> ⚠️ These are JitPack's coordinates, not the ones in this project's own `pom.xml`: `artifactId` is the
> repository name `Floyd-Core` (case sensitive) and `version` is the bare release version, without the `v`
> prefix of the git tag. The badge above always shows the latest one.

Floyd-Core is a **library**: your plugin has to shade Spring, AspectJ, HikariCP and ConfigMe itself.
GitHub Packages, building from source and the `maven-shade-plugin` setup are covered in
[Installation](https://codeNoob2281.github.io/Floyd-Core/en/guide/installation).

## 📚 Documentation

- **Guide** — [Introduction](https://codeNoob2281.github.io/Floyd-Core/en/guide/introduction) ·
  [Installation](https://codeNoob2281.github.io/Floyd-Core/en/guide/installation) ·
  [Lifecycle](https://codeNoob2281.github.io/Floyd-Core/en/guide/lifecycle) ·
  [Spring](https://codeNoob2281.github.io/Floyd-Core/en/guide/spring) ·
  [Configuration](https://codeNoob2281.github.io/Floyd-Core/en/guide/configuration) ·
  [i18n](https://codeNoob2281.github.io/Floyd-Core/en/guide/i18n) ·
  [Logging](https://codeNoob2281.github.io/Floyd-Core/en/guide/logging) ·
  [Build & test](https://codeNoob2281.github.io/Floyd-Core/en/guide/testing)
- **Modules** — [Commands](https://codeNoob2281.github.io/Floyd-Core/en/modules/command) ·
  [Permissions](https://codeNoob2281.github.io/Floyd-Core/en/modules/permission) ·
  [Database](https://codeNoob2281.github.io/Floyd-Core/en/modules/database/) ·
  [Item serialization](https://codeNoob2281.github.io/Floyd-Core/en/modules/inventory) ·
  [Utilities](https://codeNoob2281.github.io/Floyd-Core/en/modules/common)
- **More** — [Walkthrough](https://codeNoob2281.github.io/Floyd-Core/en/example/floyd-backpack) ·
  [Annotations](https://codeNoob2281.github.io/Floyd-Core/en/reference/annotations) ·
  [API index](https://codeNoob2281.github.io/Floyd-Core/en/reference/api)

## 🔨 Build & Test

```bash
mvn clean package          # target/floyd-core-{version}.jar
mvn clean package -DskipTests
mvn test
```

The documentation site lives in `wiki/` and is built with VitePress — see [wiki/README.md](wiki/README.md).

## 👨‍💻 Author

- **floyd** ([codeNoob2281](https://github.com/codeNoob2281))

## 📄 License

GPL-3.0 — see [LICENSE](LICENSE). The API may change between releases; pin a version in production.
