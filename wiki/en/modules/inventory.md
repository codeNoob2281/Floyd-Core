# Item Serialization

`ItemStack` cannot go straight into a database or YAML, so the framework provides Base64 encoding on top of Bukkit's official serialization API.

## Interface

```java
public interface ItemStackSerializer {
    String serialize(ItemStack itemStack);
    ItemStack deserialize(String serializedData);
}
```

| Implementation | Notes |
| --- | --- |
| `BukkitItemStackSerializer` | Uses `ItemStack#serializeAsBytes()` plus Base64 |

## Usage

```java
private static final ItemStackSerializer SERIALIZER = new BukkitItemStackSerializer();

// Serialize
ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
sword.addEnchant(Enchantment.SHARPNESS, 5, true);
String encoded = SERIALIZER.serialize(sword);

// Deserialize
ItemStack restored = SERIALIZER.deserialize(encoded);
```

The result is pure ASCII, safe for a `TEXT` / `VARCHAR` column or a config file.

## Behaviour

| Case | Result |
| --- | --- |
| Normal item | Base64 string |
| `AIR` or `amount <= 0` | Throws `ItemStackSerializeException("Cannot serialize empty or air ItemStack")` |
| Underlying serialization error | Throws `ItemStackSerializeException` |
| Invalid Base64 / corrupted data | Throws `ItemStackDeserializeException` |

::: warning Never serialize empty slots
Represent empty slots as `null` instead of serializing an empty item. Skipping `null` on deserialize also saves a lot of storage.
:::

## Typical Use

### In a Database

```java
// Write
Insert.insert()
        .into("player_backpack")
        .values(new FieldString("player_uuid", uuid),
                new FieldString("item_data", item == null ? null : SERIALIZER.serialize(item)))
        .execute();

// Read
String data = (String) row.get("item_data").getValue();
ItemStack item = data == null ? null : SERIALIZER.deserialize(data);
```

### In a Config File

```java
List<String> encoded = items.stream()
        .filter(Objects::nonNull)
        .map(SERIALIZER::serialize)
        .toList();
config.set("items", encoded);
```

## Caveats

| Topic | Detail |
| --- | --- |
| Version compatibility | The format is defined by Bukkit and may change across major versions; record the server version alongside backups |
| Size | NBT-heavy items produce long strings — use `TEXT`, not `VARCHAR(255)` |
| Threading | Serialization does not touch the world, so it is safe on async threads |
