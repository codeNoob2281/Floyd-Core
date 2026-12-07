# 安装与快速开始

## 环境要求

| 项目 | 要求 |
| --- | --- |
| JDK | 21 |
| Maven | 3.6+ |
| 服务端 | PaperMC 1.20.6 或更高 |
| 构建插件 | 需要 `maven-shade-plugin`（见下文） |

## 引入依赖

### 方式一：GitHub Packages

在 `pom.xml` 中声明仓库：

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/codeNoob2281/Floyd-Core</url>
    </repository>
</repositories>
```

加入依赖：

```xml
<dependency>
    <groupId>com.floyd.mc</groupId>
    <artifactId>floyd-core</artifactId>
    <version>1.0.7-SNAPSHOT</version>
</dependency>
```

GitHub Packages 需要认证，在 `~/.m2/settings.xml` 中配置一个具备 `read:packages` 权限的 Token：

```xml
<servers>
    <server>
        <id>github</id>
        <username>YOUR_GITHUB_USERNAME</username>
        <password>${env.GITHUB_TOKEN}</password>
    </server>
</servers>
```

### 方式二：本地安装

从源码构建并安装到本地仓库，适合联调框架本身：

```bash
git clone https://github.com/codeNoob2281/Floyd-Core.git
cd Floyd-Core
mvn clean install -DskipTests
```

随后在插件里引用相同坐标即可。

## 打包要求

Floyd-Core 是一个**库**，不是运行时插件。它依赖的 Spring、AspectJ、HikariCP、ConfigMe 都不会由服务端提供，必须一起打进你的插件 jar：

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

::: tip 为什么必须 shade
`paper-api` 与 `lombok` 是 `provided` 作用域，不需要打包；而 `spring-context`、`spring-aop`、`aspectjweaver`、`HikariCP`、`configme` 是 `compile` 作用域，缺一个都会在启用时抛 `NoClassDefFoundError`。
:::

## 第一个插件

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

::: warning 根命令必须声明
命令分发器在启动时调用 `Bukkit.getPluginCommand(rootCommand)`，**根命令不存在于 `plugin.yml` 会直接 NPE**。子命令则不需要单独声明。
:::

### 2. 主类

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
        // 插件启用后的业务初始化，此时 Spring 容器已就绪
        logger.info("Hello from {}", getPluginName());
    }

    @Override
    protected void cleanup() {
        // 插件停用前的收尾工作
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

::: danger 必须扫描 com.floyd.core
`SpringConfig` 上的 `@ComponentScan` 只扫描它自己所在的包 `com.floyd.core`。你的配置类必须**显式**把插件包和 `com.floyd.core` 一起扫描，否则命令分发器、配置管理器、i18n 等核心 Bean 都不会被创建。
:::

### 3. 写一个命令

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

`@SubCommandHandler` 自带 `@Component`，只要在扫描路径内就会被注册，无需在 `plugin.yml` 里写 `hello` 或 `admin` 子命令。

### 4. 启动验证

控制台应能看到类似输出：

```
[MyPlugin] Thank you for using plugin: MyPlugin
[MyPlugin] Author: floyd
```

在游戏内输入 `/myplugin hello`，以及 `/myplugin admin kick <玩家>` 验证分发与权限。

## 常见问题

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `NullPointerException` 于 `CommandDispatcher` | 根命令未在 `plugin.yml` 声明 | 补上 `commands.<rootCommand>` |
| 启动时报 `NoClassDefFoundError: org/springframework/...` | 没有 shade 依赖 | 加入 `maven-shade-plugin` |
| 命令无响应也无报错 | 插件包未被 `@ComponentScan` 覆盖 | 在配置类里补 `basePackages` |
| `IllegalArgumentException: Unsupported parameter type` | 方法参数缺少注解 | 见[命令系统](/modules/command)的参数绑定一节 |

## 下一步

- [插件生命周期](/guide/lifecycle)：理解 `onEnable` 每一步做了什么
- [命令系统](/modules/command)：完整的注解与参数绑定能力
