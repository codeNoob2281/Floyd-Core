# Utilities & Type Conversion

## StrUtil

| Method | Description |
| --- | --- |
| `EMPTY` / `SPACE` | Constants `""` / `" "` |
| `isEmpty(String)` | `null` or zero length |
| `isBlank(String)` | `null` or whitespace only |
| `emptyIfNull(String)` | `null` → `""` |
| `defaultIfBlank(String, String)` | Returns the default when blank |
| `format(String, Object...)` | `{}` placeholders (`LogMessageFormatter`); `\{}` escapes, arrays deep print, a trailing exception appends its stack trace |
| `getStackTraceString(Throwable)` | Stack trace as a string |

```java
String name = StrUtil.defaultIfBlank(input, "unknown");
logger.error(StrUtil.format("Failed to load {}", file));
```

See [Logging](/en/guide/logging) for the full placeholder rules. Escaping follows backslash parity: `\\{}` stays a placeholder and keeps both backslashes (unlike slf4j).

## FileUtil

| Method | Description |
| --- | --- |
| `BUFFER_SIZE` | 8192 |
| `readString(File, Charset)` | Read the whole file with a charset |
| `writeString(File, String, Charset)` | Write (overwrite) with a charset |
| `getFileNameSuffix(String)` | Extension, `null` when absent |
| `getFileNameWithoutSuffix(String)` | File name without extension |

`getFileNameWithoutSuffix` is what the i18n module uses to derive locale keys: `zh_cn.yml` → `zh_cn`.

## DateUtil

| Method / constant | Description |
| --- | --- |
| `DEFAULT_DATE_FORMAT` | `yyyy-MM-dd` |
| `DEFAULT_DATE_TIME_FORMAT` | `yyyy-MM-dd HH:mm:ss` |
| `PURE_DATE_FORMAT` | `yyyyMMdd` |
| `PURE_DATE_TIME_FORMAT` | `yyyyMMddHHmmss` |
| `formatDate(Date)` | Default date format |
| `formatDateTime(Date)` | Default date-time format |
| `format(Date, String)` | Custom pattern |

::: tip SimpleDateFormat is not thread-safe
`DateUtil` creates a new `SimpleDateFormat` per call, so it is thread-safe, at the cost of an allocation per call.
:::

## Trie

A prefix tree, the structure behind command completion.

| Method | Description |
| --- | --- |
| `insert(String)` | Insert a full command string (e.g. `backpack clear confirm`) |
| `insertAll(List<String>)` | Insert many |
| `contains(String)` | Exact presence |
| `remove(String)` | Remove |
| `getByPrefix(String)` | All commands starting with the prefix |
| `clear()` | Reset |

```java
Trie trie = new Trie();
trie.insertAll(List.of("shop list", "shop buy", "shop sell"));
trie.getByPrefix("shop b");   // ["shop buy"]
```

## TypeConverter

Converts command argument strings into target types; the engine behind `@SubCommandParam`.

```java
int level = (int) TypeConverter.convert("5", int.class);
```

### Built-in Conversions

See [Command System · Type Conversion](/en/modules/command#type-conversion). The default `DefaultTypeConvertProvider` covers primitives, enums and `UUID`.

### Custom Providers

Implement `TypeConvertProvider` and register it as a bean; `TypeConvertConfiguration` adds it after the context initializes:

```java
@Component
public class WorldTypeConvertProvider implements TypeConvertProvider {

    @Override
    public boolean support(Class<?> targetType) {
        return targetType == World.class;
    }

    @Override
    public Object convert(String value, Class<?> targetType) {
        World world = Bukkit.getWorld(value);
        if (world == null) {
            throw new TypeConversionException("World not found: " + value);
        }
        return world;
    }
}
```

Then bind it directly in a command:

```java
@SubCommandMapping(commands = "tp")
public void tp(CommandSender sender, @SubCommandParam(index = 0) World world) { ... }
```

::: tip Resolution order
`TypeConverter` walks custom providers first (a `CopyOnWriteArrayList` in registration order) and only falls back to the default provider when none supports the type. Custom providers can therefore override defaults (for example a `Player` provider that also accepts offline players).
:::

### Manual Registration

Outside Spring (unit tests, for instance):

```java
TypeConverter.addProvider(new MyTypeConvertProvider());
```

## Exception Types

| Exception | Scenario |
| --- | --- |
| `TypeConversionException` | Conversion failed (bad number, unknown enum, player offline) |
| `PluginBizException` | Business exception wrapper, unchecked |
| `ParameterBindingException` | Command parameter binding failure (internal, converted into a player message) |
| `CommandInvokeException` | Reflective invocation of the command method failed |
| `ItemStackSerializeException` / `ItemStackDeserializeException` | Item serialization failure |
