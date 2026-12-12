# 工具与类型转换

## StrUtil

| 方法 | 说明 |
| --- | --- |
| `EMPTY` / `SPACE` | 常量 `""` / `" "` |
| `isEmpty(String)` | `null` 或长度 0 |
| `isBlank(String)` | `null` 或全空白 |
| `emptyIfNull(String)` | `null` → `""` |
| `defaultIfBlank(String, String)` | 空白时返回默认值 |
| `format(String, Object...)` | `{}` 占位符（`LogMessageFormatter`）；`\{}` 转义、数组深打印、最后一个参数为异常时追加堆栈 |
| `getStackTraceString(Throwable)` | 异常堆栈转字符串 |

```java
String name = StrUtil.defaultIfBlank(input, "unknown");
logger.error(StrUtil.format("Failed to load {}", file));
```

占位符语义详见[日志系统](/guide/logging)。注意转义按反斜杠奇偶判定：`\\{}` 仍当占位符并保留两个反斜杠（与 slf4j 不同）。

## FileUtil

| 方法 | 说明 |
| --- | --- |
| `BUFFER_SIZE` | 8192 |
| `readString(File, Charset)` | 按字符集读取全文 |
| `writeString(File, String, Charset)` | 按字符集写入（覆盖） |
| `getFileNameSuffix(String)` | 扩展名，无扩展名返回 `null` |
| `getFileNameWithoutSuffix(String)` | 去掉扩展名的文件名 |

`getFileNameWithoutSuffix` 是 i18n 模块解析 locale 键的基础：`zh_cn.yml` → `zh_cn`。

## DateUtil

| 方法 / 常量 | 说明 |
| --- | --- |
| `DEFAULT_DATE_FORMAT` | `yyyy-MM-dd` |
| `DEFAULT_DATE_TIME_FORMAT` | `yyyy-MM-dd HH:mm:ss` |
| `PURE_DATE_FORMAT` | `yyyyMMdd` |
| `PURE_DATE_TIME_FORMAT` | `yyyyMMddHHmmss` |
| `formatDate(Date)` | 按默认日期格式 |
| `formatDateTime(Date)` | 按默认日期时间格式 |
| `format(Date, String)` | 自定义模式 |

::: tip SimpleDateFormat 非线程安全
`DateUtil` 每次调用都新建 `SimpleDateFormat`，因此是线程安全的，但高频调用会有对象分配开销。
:::

## Trie

前缀树，命令补全的底层结构。

| 方法 | 说明 |
| --- | --- |
| `insert(String)` | 插入一条完整命令（如 `backpack clear confirm`） |
| `insertAll(List<String>)` | 批量插入 |
| `contains(String)` | 是否精确存在 |
| `remove(String)` | 删除 |
| `getByPrefix(String)` | 前缀匹配，返回所有以该前缀开头的完整命令 |
| `clear()` | 清空 |

```java
Trie trie = new Trie();
trie.insertAll(List.of("shop list", "shop buy", "shop sell"));
trie.getByPrefix("shop b");   // ["shop buy"]
```

## TypeConverter

把命令参数字符串转换成目标类型，是 `@SubCommandParam` 的底层能力。

```java
int level = (int) TypeConverter.convert("5", int.class);
```

### 内置转换

见[命令系统 · 类型转换](/modules/command#类型转换)。默认实现 `DefaultTypeConvertProvider` 支持基础类型、枚举与 `UUID`。

### 扩展转换器

实现 `TypeConvertProvider` 并注册为 Bean，`TypeConvertConfiguration` 会在容器初始化后自动注册：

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

之后就能在命令里直接绑定：

```java
@SubCommandMapping(commands = "tp")
public void tp(CommandSender sender, @SubCommandParam(index = 0) World world) { ... }
```

::: tip 注册顺序
`TypeConverter` 先遍历自定义 Provider（`CopyOnWriteArrayList`，按注册顺序），全部不匹配时才用默认实现。因此自定义 Provider 可以覆盖默认行为（例如把 `Player` 换成支持离线玩家）。
:::

### 手动注册

非 Spring 环境（如单元测试）可以手动添加：

```java
TypeConverter.addProvider(new MyTypeConvertProvider());
```

## 异常类型

| 异常 | 场景 |
| --- | --- |
| `TypeConversionException` | 转换失败（数字格式、枚举不存在、玩家不在线等） |
| `PluginBizException` | 业务异常包装，运行时异常 |
| `ParameterBindingException` | 命令参数绑定失败（内部使用，最终转为玩家提示） |
| `CommandInvokeException` | 命令方法反射调用失败 |
| `ItemStackSerializeException` / `ItemStackDeserializeException` | 物品序列化失败 |
