package com.floyd.core.database.orm.meta;

import com.floyd.core.database.orm.annotation.Column;
import com.floyd.core.database.orm.annotation.Convert;
import com.floyd.core.database.orm.annotation.EnumType;
import com.floyd.core.database.orm.annotation.Enumerated;
import com.floyd.core.database.orm.annotation.Id;
import com.floyd.core.database.orm.annotation.IdStrategy;
import com.floyd.core.database.orm.annotation.Table;
import com.floyd.core.database.orm.converter.ValueConverter;
import com.floyd.core.database.orm.exception.EntityMappingException;
import com.floyd.core.database.orm.type.handler.ConvertedTypeHandler;
import com.floyd.core.database.orm.type.handler.EnumTypeHandler;
import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class EntityMetaRegistryTest {

    private final EntityMetaRegistry registry = new EntityMetaRegistry();

    @Test
    public void testRequire_MapsTableAndColumnNames() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);

        assertEquals("player_data", meta.tableName());
        assertEquals(PlayerData.class, meta.type());
        assertEquals(List.of("id", "playerUuid", "level", "active", "nickname", "state"),
                meta.columns().stream().map(ColumnMeta::property).toList());
        assertEquals(List.of("id", "player_uuid", "level", "active", "nickname", "state"),
                meta.columns().stream().map(ColumnMeta::columnName).toList());
    }

    @Test
    public void testRequire_SkipsStaticTransientAndIgnoredFields() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);

        assertNull(meta.column("cached"));
        assertNull(meta.column("derived"));
        assertNull(meta.column("CONSTANT"));
    }

    @Test
    public void testRequire_ExcludesGeneratedIdFromInsertAndUpdate() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);

        assertTrue(meta.idColumn().isId());
        assertTrue(meta.idColumn().isDatabaseGenerated());
        assertEquals(IdStrategy.AUTO, meta.idStrategy());
        assertEquals(List.of("playerUuid", "level", "active", "nickname", "state"),
                meta.insertColumns().stream().map(ColumnMeta::property).toList());
        assertEquals(List.of("playerUuid", "level", "active", "nickname", "state"),
                meta.updatableColumns().stream().map(ColumnMeta::property).toList());
    }

    @Test
    public void testRequire_KeepsAssignedIdsInsertable() {
        EntityMeta<SnowflakeRow> snowflake = registry.require(SnowflakeRow.class);
        assertTrue(snowflake.insertColumns().stream().anyMatch(column -> column.property().equals("id")));
        assertEquals(IdStrategy.SNOWFLAKE, snowflake.idStrategy());

        EntityMeta<UuidRow> uuid = registry.require(UuidRow.class);
        assertTrue(uuid.insertColumns().stream().anyMatch(column -> column.property().equals("id")));
        assertEquals(IdStrategy.UUID, uuid.idStrategy());
    }

    @Test
    public void testRequire_IncludesSuperclassColumnsFirst() {
        EntityMeta<ChildRow> meta = registry.require(ChildRow.class);

        assertEquals(List.of("id", "createdAt", "name"),
                meta.columns().stream().map(ColumnMeta::property).toList());
        assertEquals("id", meta.idColumn().property());
    }

    @Test
    public void testRequire_CachesMetadata() {
        assertSame(registry.require(PlayerData.class), registry.require(PlayerData.class));
    }

    @Test
    public void testRequire_ThrowsWhenTableMissing() {
        EntityMappingException exception = assertThrows(EntityMappingException.class,
                () -> registry.require(NoTable.class));
        assertTrue(exception.getMessage().contains("@Table"));
    }

    @Test
    public void testRequire_ThrowsWhenIdMissing() {
        EntityMappingException exception = assertThrows(EntityMappingException.class,
                () -> registry.require(NoId.class));
        assertTrue(exception.getMessage().contains("@Id"));
    }

    @Test
    public void testRequire_ThrowsWhenMultipleIdsDeclared() {
        assertThrows(EntityMappingException.class, () -> registry.require(MultipleId.class));
    }

    @Test
    public void testRequire_ThrowsOnDuplicateColumnNames() {
        EntityMappingException exception = assertThrows(EntityMappingException.class,
                () -> registry.require(DuplicateColumn.class));
        assertTrue(exception.getMessage().contains("name"));
    }

    @Test
    public void testRequire_RejectsAutoIdOnNonNumericField() {
        assertThrows(EntityMappingException.class, () -> registry.require(AutoIdOnString.class));
    }

    @Test
    public void testRequire_RejectsUuidStrategyOnNonUuidField() {
        assertThrows(EntityMappingException.class, () -> registry.require(BadUuidId.class));
    }

    @Test
    public void testRequire_RejectsSnowflakeStrategyOnNonLongField() {
        assertThrows(EntityMappingException.class, () -> registry.require(BadSnowflakeId.class));
    }

    @Test
    public void testRequire_RejectsAbstractEntity() {
        assertThrows(EntityMappingException.class, () -> registry.require(AbstractEntity.class));
    }

    @Test
    public void testRequire_RejectsEntityWithoutNoArgConstructor() {
        assertThrows(EntityMappingException.class, () -> registry.require(NoDefaultConstructor.class));
    }

    @Test
    public void testRequire_UsesEnumHandlerForEnumFields() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);
        assertInstanceOf(EnumTypeHandler.class, meta.requireColumn("state").typeHandler());
    }

    @Test
    public void testRequire_HonoursOrdinalEnumStorage() {
        ColumnMeta column = registry.require(OrdinalEnumRow.class).requireColumn("state");

        assertEquals(Types.INTEGER, column.typeHandler().sqlType());
    }

    @Test
    public void testRequire_UsesConvertedHandlerForAnnotatedFields() {
        ColumnMeta column = registry.require(ConvertedRow.class).requireColumn("code");

        assertInstanceOf(ConvertedTypeHandler.class, column.typeHandler());
        assertEquals(Types.VARCHAR, column.typeHandler().sqlType());
    }

    @Test
    public void testRequireColumn_ResolvesByPropertyAndColumnName() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);

        assertSame(meta.requireColumn("playerUuid"), meta.requireColumn("player_uuid"));
        assertEquals("player_uuid", meta.requireColumn("PLAYER_UUID").columnName());
    }

    @Test
    public void testRequireColumn_ThrowsForUnknownProperty() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);

        EntityMappingException exception = assertThrows(EntityMappingException.class,
                () -> meta.requireColumn("unknown"));
        assertTrue(exception.getMessage().contains("playerUuid"));
    }

    @Test
    public void testNewInstance_CreatesEmptyEntity() {
        PlayerData data = registry.require(PlayerData.class).newInstance();

        assertNotNull(data);
        assertNull(data.id);
    }

    @Test
    public void testColumnAccessors_ReadAndWriteFields() {
        EntityMeta<PlayerData> meta = registry.require(PlayerData.class);
        PlayerData data = new PlayerData();

        meta.requireColumn("level").write(data, 12);
        meta.requireColumn("nickname").write(data, "floyd");
        meta.setId(data, 42L);

        assertEquals(12, meta.requireColumn("level").read(data));
        assertEquals("floyd", meta.requireColumn("nickname").read(data));
        assertEquals(42L, meta.idValue(data));
    }

    @Test
    public void testClear_DropsCachedMetadata() {
        EntityMeta<PlayerData> first = registry.require(PlayerData.class);

        registry.clear();

        assertTrue(first != registry.require(PlayerData.class));
    }

    private enum Switch {
        ON, OFF
    }

    @Table("player_data")
    public static class PlayerData {

        @Id
        private Long id;
        @Column("player_uuid")
        private UUID playerUuid;
        private int level;
        private boolean active;
        private String nickname;
        private transient String cached;
        @Column(ignore = true)
        private String derived;
        private static final String CONSTANT = "x";
        private Switch state;
    }

    @Table("snowflake_row")
    public static class SnowflakeRow {

        @Id(strategy = IdStrategy.SNOWFLAKE)
        private Long id;
        private String name;
    }

    @Table("uuid_row")
    public static class UuidRow {

        @Id(strategy = IdStrategy.UUID)
        private UUID id;
        private String name;
    }

    public static class BaseRow {

        @Id
        private Long id;
        private Instant createdAt;
    }

    @Table("child_table")
    public static class ChildRow extends BaseRow {

        private String name;
    }

    public static class NoTable {

        @Id
        private Long id;
    }

    @Table("no_id")
    public static class NoId {

        private String name;
    }

    @Table("multiple_id")
    public static class MultipleId {

        @Id
        private Long first;
        @Id
        private Long second;
    }

    @Table("duplicate_column")
    public static class DuplicateColumn {

        @Id
        private Long id;
        @Column("name")
        private String firstName;
        @Column("name")
        private String lastName;
    }

    @Table("auto_id_on_string")
    public static class AutoIdOnString {

        @Id
        private String id;
    }

    @Table("bad_uuid_id")
    public static class BadUuidId {

        @Id(strategy = IdStrategy.UUID)
        private Long id;
    }

    @Table("bad_snowflake_id")
    public static class BadSnowflakeId {

        @Id(strategy = IdStrategy.SNOWFLAKE)
        private Integer id;
    }

    @Table("abstract_entity")
    public abstract static class AbstractEntity {

        @Id
        private Long id;
    }

    @Table("no_default_constructor")
    public static class NoDefaultConstructor {

        @Id
        private Long id;

        public NoDefaultConstructor(Long id) {
            this.id = id;
        }
    }

    @Table("ordinal_enum_row")
    public static class OrdinalEnumRow {

        @Id
        private Long id;
        @Enumerated(EnumType.ORDINAL)
        private Switch state;
    }

    @Table("converted_row")
    public static class ConvertedRow {

        @Id
        private Long id;
        @Convert(UppercaseConverter.class)
        private String code;
    }

    /**
     * Upper cases the value on the way in, lower cases it on the way out.
     */
    public static class UppercaseConverter implements ValueConverter<String, String> {

        @Override
        public String toDatabase(String attribute) {
            return attribute.toUpperCase();
        }

        @Override
        public String fromDatabase(String column) {
            return column.toLowerCase();
        }
    }
}
