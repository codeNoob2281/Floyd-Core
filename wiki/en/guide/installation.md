# Installation

## Requirements

| Item | Requirement |
| --- | --- |
| JDK | 21 |
| Maven | 3.6+ |
| Server | PaperMC 1.20.6 or newer |
| Packaging | `maven-shade-plugin` (see below) |

## Adding the Dependency

Floyd-Core is a **library**, not a plugin you can drop into `plugins/`. Pick one of the two remote repositories below; installing from source is the fallback:

- **JitPack** (recommended): built straight from the GitHub source, no authentication for public repositories, follows the git tag.
- **GitHub Packages**: pushed by CI when a release is published, needs a token, useful when you want frozen artifacts or an internal mirror.

### Option 1: JitPack

::: code-group

```xml [Maven]
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.codeNoob2281</groupId>
    <artifactId>Floyd-Core</artifactId>
    <version>{{version}}</version>
</dependency>
```

```groovy [Gradle]
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.codeNoob2281:Floyd-Core:{{version}}'
}
```

:::

::: warning The coordinates are not the ones in pom.xml
JitPack rewrites single-module Maven projects to `com.github.user:repo:tag`. Three things are easy to get wrong:

- `groupId` is `com.github.codeNoob2281`, **not** `com.floyd.mc`;
- `artifactId` is the repository name `Floyd-Core` and is **case sensitive** — `floyd-core` returns 404;
- `version` is the latest stable release (currently `{{version}}`, the newest release tag, without `v`); to use unreleased code from `main`, depend on `main-SNAPSHOT` (JitPack builds it from the branch) or install from source.
:::

JitPack only starts building a version when it is first requested (30–60 seconds), so Maven may report `Could not find artifact` once — just retry. Watch the progress at `https://jitpack.io/com/github/codeNoob2281/Floyd-Core/{{version}}/build.log`.

With Kotlin DSL use `repositories { maven("https://jitpack.io") }` and `implementation("com.github.codeNoob2281:Floyd-Core:{{version}}")`.

### Option 2: GitHub Packages

CI pushes the artifact to GitHub Packages when a release is published, and republishes the `-SNAPSHOT` version on every push to `main`. This uses the native Maven coordinates (`groupId` is `com.floyd.mc`), with the released version `{{version}}`:

::: code-group

```xml [Maven]
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/codeNoob2281/Floyd-Core</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.floyd.mc</groupId>
    <artifactId>floyd-core</artifactId>
    <version>{{version}}</version>
</dependency>
```

```groovy [Gradle]
repositories {
    maven {
        url = uri('https://maven.pkg.github.com/codeNoob2281/Floyd-Core')
        credentials {
            username = System.getenv('GITHUB_ACTOR')
            password = System.getenv('GITHUB_TOKEN')
        }
    }
}

dependencies {
    implementation 'com.floyd.mc:floyd-core:{{version}}'
}
```

:::

GitHub Packages requires authentication. Add a token with `read:packages` to `~/.m2/settings.xml`:

```xml
<servers>
    <server>
        <id>github</id>
        <username>YOUR_GITHUB_USERNAME</username>
        <password>${env.GITHUB_TOKEN}</password>
    </server>
</servers>
```

::: tip Using a snapshot
A `-SNAPSHOT` is republished on every push to `main`. Enable `<snapshots><enabled>true</enabled></snapshots>` on the repository and build with `mvn -U` (Gradle: `--refresh-dependencies`), otherwise the local cache wins.
:::

### Installing from source

When you work on the framework itself, build from source and install into the local repository:

```bash
git clone https://github.com/codeNoob2281/Floyd-Core.git
cd Floyd-Core
mvn clean install -DskipTests
```

Then reference `com.floyd.mc:floyd-core`, with the version taken from `project.version` in `pom.xml` (the development line is a `-SNAPSHOT`).

## Packaging

Floyd-Core is a **library**, not a runtime plugin. Spring, AspectJ, HikariCP and ConfigMe are not provided by the server, so they must be shaded into your plugin jar:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-shade-plugin</artifactId>
    <version>3.5.3</version>
    <executions>
        <execution>
            <phase>package</phase>
            <goals>
                <goal>shade</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

::: tip Why shading is mandatory
`paper-api` and `lombok` are `provided` and must not be bundled. `spring-context`, `spring-aop`, `aspectjweaver`, `HikariCP` and `configme` are `compile` scope — missing any of them results in `NoClassDefFoundError` at enable time.
:::

## Your First Plugin

### 1. plugin.yml

```yaml
name: MyPlugin
version: 1.0.0
main: com.example.myplugin.MyPlugin
api-version: '1.21'
authors: [ you ]
commands:
  myplugin:
    description: Demo command
```

::: warning The root command must be declared
At startup the dispatcher calls `Bukkit.getPluginCommand(rootCommand)`. **A root command missing from `plugin.yml` causes a `NullPointerException`.** Sub-commands do not need their own entries.
:::

### 2. Main class

```java
package com.example.myplugin;

import com.floyd.core.FloydPlugin;
import com.floyd.core.logging.ConsoleLoggerFactory;
import com.floyd.core.logging.Logger;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import java.util.List;

public class MyPlugin extends FloydPlugin {

    private static final Logger logger = ConsoleLoggerFactory.get(MyPlugin.class);

    @Override
    public String getPluginName() {
        return "MyPlugin";
    }

    @Override
    protected void initialize() {
        // Business initialization; the Spring context is ready at this point
        logger.info("Hello from {}", getPluginName());
    }

    @Override
    protected void cleanup() {
        // Teardown before the plugin is disabled
    }

    @Override
    protected List<Class<?>> getCustomConfigClasses() {
        return List.of(SpringApplication.class);
    }

    @Configuration
    @ComponentScan(basePackages = {"com.example.myplugin", "com.floyd.core"})
    public static class SpringApplication {
    }
}
```

::: danger You must scan com.floyd.core
`@ComponentScan` on `SpringConfig` only scans its own package, `com.floyd.core`. Your configuration class must **explicitly** scan both your plugin package and `com.floyd.core`, otherwise the dispatcher, settings manager, i18n and other core beans are never created.
:::

### 3. A command

```java
package com.example.myplugin.command;

import com.floyd.core.command.SubCommandHandler;
import com.floyd.core.command.SubCommandMapping;
import com.floyd.core.command.param.SubCommandParam;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@SubCommandHandler(rootCommand = "myplugin")
public class MyCommandHandler {

    @SubCommandMapping(commands = "hello")
    public void hello(CommandSender sender) {
        sender.sendMessage("Hello!");
    }

    @SubCommandMapping(commands = {"admin", "kick"}, permission = "myplugin.admin")
    public boolean kick(CommandSender sender, @SubCommandParam(index = 0) Player target) {
        target.kick();
        return true;
    }
}
```

`@SubCommandHandler` is meta-annotated with `@Component`, so it is registered as soon as it falls inside the scanned packages. Neither `hello` nor `admin` needs an entry in `plugin.yml`.

### 4. Verify

The console should show something like:

```
[MyPlugin] Thank you for using plugin: MyPlugin
[MyPlugin] Author: floyd
```

Then run `/myplugin hello` and `/myplugin admin kick <player>` in game to verify dispatch and permissions.

## Troubleshooting

| Symptom | Cause | Fix |
| --- | --- | --- |
| `NullPointerException` in `CommandDispatcher` | Root command not declared in `plugin.yml` | Add `commands.<rootCommand>` |
| `NoClassDefFoundError: org/springframework/...` at startup | Dependencies not shaded | Add `maven-shade-plugin` |
| Command does nothing and no error | Plugin package not scanned | Add it to `basePackages` |
| `IllegalArgumentException: Unsupported parameter type` | Method parameter lacks an annotation | See [parameter binding](/en/modules/command#parameter-binding) |

## Next Steps

- [Plugin Lifecycle](/en/guide/lifecycle): what each `onEnable` step does
- [Command System](/en/modules/command): the full annotation and binding reference
