package com.floyd.core.database.orm.mapper;

import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.Test;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * @author floyd
 */
public class EntityRowMapperTest {

    private final EntityMetaRegistry registry = new EntityMetaRegistry();
    private final EntityMeta<TestEntities.Backpack> meta = registry.require(TestEntities.Backpack.class);
    private final EntityRowMapper<TestEntities.Backpack> mapper = new EntityRowMapper<>(meta);
    private final ResultSet resultSet = mock(ResultSet.class);

    @Test
    public void testResolveIndexes_UsesColumnNames() throws SQLException {
        when(resultSet.findColumn("id")).thenReturn(1);
        when(resultSet.findColumn("owner")).thenReturn(2);
        when(resultSet.findColumn("name")).thenReturn(3);
        when(resultSet.findColumn("level")).thenReturn(4);
        when(resultSet.findColumn("locked")).thenReturn(5);
        when(resultSet.findColumn("created_at")).thenReturn(6);

        int[] indexes = mapper.resolveIndexes(resultSet);

        assertEquals(6, indexes.length);
        assertEquals(1, indexes[0]);
        assertEquals(6, indexes[5]);
    }

    @Test
    public void testResolveIndexes_PropagatesMissingColumn() throws SQLException {
        when(resultSet.findColumn("id")).thenThrow(new SQLException("column not found"));

        assertThrows(SQLException.class, () -> mapper.resolveIndexes(resultSet));
    }

    @Test
    public void testMap_ConvertsEveryMappedType() throws SQLException {
        UUID owner = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-05-06T07:08:09Z");
        when(resultSet.getObject(1)).thenReturn(11L);
        when(resultSet.getObject(2)).thenReturn(owner.toString());
        when(resultSet.getObject(3)).thenReturn("main");
        when(resultSet.getObject(4)).thenReturn(5);
        when(resultSet.getObject(5)).thenReturn(1);
        when(resultSet.getObject(6)).thenReturn(java.sql.Timestamp.from(createdAt));

        TestEntities.Backpack backpack = mapper.map(resultSet, new int[]{1, 2, 3, 4, 5, 6});

        assertEquals(11L, backpack.getId());
        assertEquals(owner, backpack.getOwner());
        assertEquals("main", backpack.getName());
        assertEquals(5, backpack.getLevel());
        assertTrue(backpack.isLocked());
        assertEquals(createdAt, backpack.getCreatedAt());
    }

    @Test
    public void testMap_LeavesDefaultsForNullColumns() throws SQLException {
        when(resultSet.getObject(1)).thenReturn(null);
        when(resultSet.getObject(2)).thenReturn(null);
        when(resultSet.getObject(3)).thenReturn(null);
        when(resultSet.getObject(4)).thenReturn(null);
        when(resultSet.getObject(5)).thenReturn(null);
        when(resultSet.getObject(6)).thenReturn(null);

        TestEntities.Backpack backpack = mapper.map(resultSet, new int[]{1, 2, 3, 4, 5, 6});

        assertNull(backpack.getId());
        assertNull(backpack.getOwner());
        assertNull(backpack.getName());
        assertEquals(0, backpack.getLevel());
        assertFalse(backpack.isLocked());
        assertNull(backpack.getCreatedAt());
    }

    @Test
    public void testMap_ResolvesIndexesWhenCalledDirectly() throws SQLException {
        when(resultSet.findColumn("id")).thenReturn(1);
        when(resultSet.findColumn("owner")).thenReturn(2);
        when(resultSet.findColumn("name")).thenReturn(3);
        when(resultSet.findColumn("level")).thenReturn(4);
        when(resultSet.findColumn("locked")).thenReturn(5);
        when(resultSet.findColumn("created_at")).thenReturn(6);
        when(resultSet.getObject(3)).thenReturn("direct");

        TestEntities.Backpack backpack = mapper.map(resultSet);

        assertEquals("direct", backpack.getName());
    }
}
