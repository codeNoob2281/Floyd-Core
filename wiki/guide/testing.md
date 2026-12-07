# 构建与测试

## 构建

```bash
# 完整构建（含测试）
mvn clean package

# 跳过测试
mvn clean package -DskipTests

# 安装到本地仓库，供其他插件项目引用
mvn clean install
```

产物：

| 文件 | 说明 |
| --- | --- |
| `target/floyd-core-{version}.jar` | 主产物（库） |
| `target/floyd-core-{version}-sources.jar` | 源码包，由 `maven-source-plugin` 生成 |

::: tip 关于 fat jar
README 里提到的 `-shaded.jar` 在当前 `pom.xml` 中并不存在。使用方需要自己在插件项目里通过 `maven-shade-plugin` 打包依赖，见[安装与快速开始](/guide/installation#打包要求)。
:::

## 测试

```bash
# 全部测试
mvn test

# 单个测试类
mvn test -Dtest=TrieCommandCompleterTest

# 单个测试方法
mvn test -Dtest=TrieCommandCompleterTest#testComplete_WithPermission
```

技术栈：JUnit 5.11.0 + Mockito 5.21.0（没有引入 `spring-test`）。

## 测试基类

框架提供两级基类，按需选择：

| 基类 | 提供能力 | 适用场景 |
| --- | --- | --- |
| `BaseTest` | `@BeforeAll` 中初始化 `ConsoleLogger` | 需要日志的纯单元测试 |
| `AbstractSpringTest`（继承 `BaseTest`） | 额外创建 `AnnotationConfigApplicationContext`，并 `mockStatic` 掉 `FloydPlugin.getPluginDataPath()` | 需要 Spring 容器的测试 |

选择原则：

```
需要 Spring 容器？ ── 是 ──▶ AbstractSpringTest
        │
        否
        ▼
需要 Logger？ ── 是 ──▶ BaseTest
        │
        否
        ▼
     什么都不继承（如 TypeConverterTest）
```

## 约定

| 约定 | 示例 |
| --- | --- |
| 类名以 `Test` 结尾 | `PermissionAspectTest` |
| 方法名 `testXxx_Yyy`，下划线分隔场景 | `testInvoke_MissingRequiredParam` |
| Bukkit 类型必须 mock | `CommandSender`、`Player`、`Bukkit` |
| 测试夹具用内部 `public static` 类或同包 `@Component` | `SpringTestConfig`、`DemoCommandExecutor` |
| 测试资源放 `src/test/resources` | `config.yml`、`language/*.yml` |

### 示例

```java
class TypeConverterTest {

    @Test
    void testConvert_StringToInteger() {
        assertEquals(42, TypeConverter.convert("42", Integer.class));
    }

    @Test
    void testConvert_InvalidNumber() {
        assertThrows(TypeConversionException.class,
                () -> TypeConverter.convert("abc", Integer.class));
    }
}
```

需要 mock 静态方法时：

```java
try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
    bukkit.when(() -> Bukkit.getPlayer("Steve")).thenReturn(player);
    // ...
}
```

## 开发流程

仓库要求所有功能开发与缺陷修复走 TDD：

1. **Red**：先写失败的测试
2. **Green**：写最小实现让测试通过
3. **Refactor**：在测试保护下清理代码

提交信息使用英文并遵循 Conventional Commits（`feat` / `fix` / `refactor` / `docs` / `chore` / `test`），规则见仓库 `.agents/rules/commit-message.md`。

## 持续集成

`.github/workflows/maven-publish.yml` 在 GitHub Release 创建时触发：JDK 21 构建后执行 `mvn deploy` 发布到 GitHub Packages。
