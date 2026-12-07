# Build & Test

## Building

```bash
# Full build including tests
mvn clean package

# Skip tests
mvn clean package -DskipTests

# Install into the local repository for other plugin projects
mvn clean install
```

Artifacts:

| File | Description |
| --- | --- |
| `target/floyd-core-{version}.jar` | Main artifact (the library) |
| `target/floyd-core-{version}-sources.jar` | Sources, produced by `maven-source-plugin` |

::: tip About the fat jar
The `-shaded.jar` mentioned in the README does not exist in the current `pom.xml`. Consumers must bundle dependencies themselves with `maven-shade-plugin` — see [Installation](/en/guide/installation#packaging).
:::

## Testing

```bash
# All tests
mvn test

# A single test class
mvn test -Dtest=TrieCommandCompleterTest

# A single test method
mvn test -Dtest=TrieCommandCompleterTest#testComplete_WithPermission
```

Stack: JUnit 5.11.0 + Mockito 5.21.0 (no `spring-test` module).

## Test Base Classes

| Base class | Provides | Use for |
| --- | --- | --- |
| `BaseTest` | Initializes `ConsoleLogger` in `@BeforeAll` | Plain unit tests that need logging |
| `AbstractSpringTest` (extends `BaseTest`) | Additionally creates an `AnnotationConfigApplicationContext` and `mockStatic`s `FloydPlugin.getPluginDataPath()` | Tests that need a Spring context |

Decision guide:

```
Need a Spring context? ── yes ──▶ AbstractSpringTest
        │
        no
        ▼
Need a Logger? ── yes ──▶ BaseTest
        │
        no
        ▼
    extend nothing (e.g. TypeConverterTest)
```

## Conventions

| Convention | Example |
| --- | --- |
| Class names end with `Test` | `PermissionAspectTest` |
| Method names `testXxx_Yyy` | `testInvoke_MissingRequiredParam` |
| Bukkit types must be mocked | `CommandSender`, `Player`, `Bukkit` |
| Fixtures as inner `public static` classes or same-package `@Component`s | `SpringTestConfig`, `DemoCommandExecutor` |
| Test resources under `src/test/resources` | `config.yml`, `language/*.yml` |

### Example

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

Mocking statics:

```java
try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
    bukkit.when(() -> Bukkit.getPlayer("Steve")).thenReturn(player);
    // ...
}
```

## Development Workflow

All feature work and bug fixes follow TDD:

1. **Red**: write a failing test first
2. **Green**: write the minimum code to pass
3. **Refactor**: clean up with the tests green

Commit messages are in English and follow Conventional Commits (`feat` / `fix` / `refactor` / `docs` / `chore` / `test`); see `.agents/rules/commit-message.md`.

## Continuous Integration

`.github/workflows/maven-publish.yml` runs when a GitHub Release is created: it builds with JDK 21 and publishes to GitHub Packages with `mvn deploy`.
