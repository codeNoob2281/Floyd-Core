# 物品序列化

`ItemStack` 不能直接塞进数据库或 YAML，框架提供了基于 Bukkit 官方序列化 API 的 Base64 编解码。

## 接口

```java
public interface ItemStackSerializer {
    String serialize(ItemStack itemStack);
    ItemStack deserialize(String serializedData);
}
```

| 实现 | 说明 |
| --- | --- |
| `BukkitItemStackSerializer` | 使用 `ItemStack#serializeAsBytes()` + Base64 |

## 使用

```java
private static final ItemStackSerializer SERIALIZER = new BukkitItemStackSerializer();

// 序列化
ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
sword.addEnchant(Enchantment.SHARPNESS, 5, true);
String encoded = SERIALIZER.serialize(sword);

// 反序列化
ItemStack restored = SERIALIZER.deserialize(encoded);
```

结果是一个纯 ASCII 字符串，可以直接作为 `TEXT` / `VARCHAR` 列存储，也可以写进配置文件。

## 行为细节

| 场景 | 结果 |
| --- | --- |
| 正常物品 | Base64 字符串 |
| `AIR` 或 `amount <= 0` | 抛 `ItemStackSerializeException("Cannot serialize empty or air ItemStack")` |
| 序列化底层异常 | 抛 `ItemStackSerializeException` |
| Base64 非法 / 数据损坏 | 抛 `ItemStackDeserializeException` |

::: warning 空槽位不要序列化
空槽位请用 `null` 表示，不要序列化成空物品。反序列化端拿到 `null` 直接跳过即可，这样可以省下大量存储空间。
:::

## 典型用法

### 存进数据库

```java
// 写入
Insert.insert()
        .into("player_backpack")
        .values(new FieldString("player_uuid", uuid),
                new FieldString("item_data", item == null ? null : SERIALIZER.serialize(item)))
        .execute();

// 读取
String data = (String) row.get("item_data").getValue();
ItemStack item = data == null ? null : SERIALIZER.deserialize(data);
```

### 存进配置文件

```java
List<String> encoded = items.stream()
        .filter(Objects::nonNull)
        .map(SERIALIZER::serialize)
        .toList();
config.set("items", encoded);
```

## 注意事项

| 事项 | 说明 |
| --- | --- |
| 版本兼容 | 序列化格式由 Bukkit 定义，跨大版本升级时字段可能变化，备份文件建议附带服务端版本 |
| 体积 | 带 NBT 的物品串会很长，`VARCHAR(255)` 往往不够，用 `TEXT` |
| 线程 | 序列化本身不访问世界，可在异步线程执行 |
