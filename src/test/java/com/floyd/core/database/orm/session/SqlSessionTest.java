package com.floyd.core.database.orm.session;

import com.floyd.core.BaseTest;
import com.floyd.core.database.ConnectionProvider;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.database.orm.id.SnowflakeIdGenerator;
import com.floyd.core.database.orm.id.UuidIdGenerator;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * @author floyd
 */
public class SqlSessionTest extends BaseTest {

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private SqlSessionFactory factory;

    @BeforeEach
    public void setUp() throws SQLException {
        ConnectionProvider provider = mock(ConnectionProvider.class);
        when(provider.getType()).thenReturn(DatabaseType.MYSQL);
        when(provider.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(connection.prepareStatement(anyString(), anyInt())).thenReturn(statement);
        when(connection.getAutoCommit()).thenReturn(true);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(statement.executeUpdate()).thenReturn(1);
        factory = new SqlSessionFactory(provider, new EntityMetaRegistry(), new UuidIdGenerator(),
                new SnowflakeIdGenerator(), 2);
    }

    @Test
    public void testInsert_ReadsBackTheGeneratedKey() throws SQLException {
        ResultSet keys = mock(ResultSet.class);
        when(keys.next()).thenReturn(true, false);
        when(keys.getObject(1)).thenReturn(42L);
        when(statement.getGeneratedKeys()).thenReturn(keys);

        TestEntities.Backpack backpack = new TestEntities.Backpack();
        UUID owner = UUID.randomUUID();
        backpack.setOwner(owner);
        backpack.setName("main");
        backpack.setLevel(3);

        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        assertEquals(42L, backpack.getId());
        verify(connection).prepareStatement(anyString(), eq(Statement.RETURN_GENERATED_KEYS));
        verify(statement).setString(1, owner.toString());
        verify(statement).setString(2, "main");
        verify(statement).setInt(3, 3);
        verify(statement).setObject(4, 0);
        verify(statement).setNull(5, Types.TIMESTAMP);
    }

    @Test
    public void testInsert_AssignsUuidWhenTheKeyIsMissing() throws SQLException {
        TestEntities.Token token = new TestEntities.Token();
        token.setValue("secret");

        try (SqlSession session = factory.openSession()) {
            session.insert(token);
        }

        assertNotNull(token.getId());
        verify(statement).setString(1, token.getId().toString());
        verify(statement).setString(2, "secret");
        verify(connection).prepareStatement(anyString());
    }

    @Test
    public void testInsert_AssignsSnowflakeWhenTheKeyIsMissing() throws SQLException {
        TestEntities.Home home = new TestEntities.Home();
        UUID owner = UUID.randomUUID();
        home.setOwner(owner);
        home.setWorld("world");

        try (SqlSession session = factory.openSession()) {
            session.insert(home);
        }

        assertNotNull(home.getId());
        verify(statement).setLong(1, home.getId());
        verify(statement).setString(2, owner.toString());
        verify(statement).setString(3, "world");
    }

    @Test
    public void testInsert_RejectsInputStrategyWithoutKey() throws SQLException {
        TestEntities.ManualRow row = new TestEntities.ManualRow();
        row.setName("no key");

        try (SqlSession session = factory.openSession()) {
            OrmException exception = assertThrows(OrmException.class, () -> session.insert(row));
            assertTrue(exception.getMessage().contains("IdStrategy.INPUT"));
        }

        verify(statement, never()).executeUpdate();
    }

    @Test
    public void testSelectById_ReturnsNullWhenNoRowMatches() throws SQLException {
        when(resultSet.next()).thenReturn(false);

        try (SqlSession session = factory.openSession()) {
            assertNull(session.selectById(TestEntities.Backpack.class, 1L));
        }
    }

    @Test
    public void testSelectById_MapsTheRow() throws SQLException {
        UUID owner = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-02-03T04:05:06Z");
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.findColumn("id")).thenReturn(1);
        when(resultSet.findColumn("owner")).thenReturn(2);
        when(resultSet.findColumn("name")).thenReturn(3);
        when(resultSet.findColumn("level")).thenReturn(4);
        when(resultSet.findColumn("locked")).thenReturn(5);
        when(resultSet.findColumn("created_at")).thenReturn(6);
        when(resultSet.getObject(1)).thenReturn(9L);
        when(resultSet.getObject(2)).thenReturn(owner.toString());
        when(resultSet.getObject(3)).thenReturn("main");
        when(resultSet.getObject(4)).thenReturn(4);
        when(resultSet.getObject(5)).thenReturn(1);
        when(resultSet.getObject(6)).thenReturn(java.sql.Timestamp.from(createdAt));

        TestEntities.Backpack backpack;
        try (SqlSession session = factory.openSession()) {
            backpack = session.selectById(TestEntities.Backpack.class, 9L);
        }

        assertNotNull(backpack);
        assertEquals(9L, backpack.getId());
        assertEquals(owner, backpack.getOwner());
        assertEquals("main", backpack.getName());
        assertEquals(4, backpack.getLevel());
        assertTrue(backpack.isLocked());
        assertEquals(createdAt, backpack.getCreatedAt());
        verify(statement).setLong(1, 9L);
    }

    @Test
    public void testSelectOne_LimitsTheQueryToTwoRowsAndRejectsMultipleRows() throws SQLException {
        when(resultSet.next()).thenReturn(true, true, false);

        try (SqlSession session = factory.openSession()) {
            assertThrows(OrmException.class, () -> session.selectOne(TestEntities.Backpack.class, null));
        }

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertTrue(sql.getValue().endsWith(" LIMIT 2"));
    }

    @Test
    public void testSelectList_AppliesConditionAndSort() throws SQLException {
        when(resultSet.next()).thenReturn(false);

        try (SqlSession session = factory.openSession()) {
            session.selectList(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).ge(TestEntities.Backpack::getLevel, 2),
                    Sort.desc(TestEntities.Backpack.class, TestEntities.Backpack::getId));
        }

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertEquals("SELECT `id`, `owner`, `name`, `level`, `locked`, `created_at` FROM `player_backpack`"
                + " WHERE `level` >= ? ORDER BY `id` DESC", sql.getValue());
        verify(statement).setObject(1, 2);
    }

    @Test
    public void testCount_ReturnsTheValue() throws SQLException {
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getLong(1)).thenReturn(7L);

        try (SqlSession session = factory.openSession()) {
            assertEquals(7L, session.count(TestEntities.Backpack.class, null));
        }
    }

    @Test
    public void testUpdateById_BindsTheKeyLast() throws SQLException {
        TestEntities.Backpack backpack = new TestEntities.Backpack();
        backpack.setId(9L);
        backpack.setName("renamed");

        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.updateById(backpack));
        }

        verify(statement).setString(2, "renamed");
        verify(statement).setLong(6, 9L);
    }

    @Test
    public void testUpdateById_RejectsEntityWithoutKey() {
        TestEntities.Backpack backpack = new TestEntities.Backpack();

        try (SqlSession session = factory.openSession()) {
            OrmException exception = assertThrows(OrmException.class, () -> session.updateById(backpack));
            assertTrue(exception.getMessage().contains("no primary key value"));
        }
    }

    @Test
    public void testUpdateSelective_BindsOnlyNonNullColumns() throws SQLException {
        TestEntities.Backpack backpack = new TestEntities.Backpack();
        backpack.setId(9L);
        backpack.setName("renamed");
        backpack.setLevel(5);

        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.updateSelective(backpack));
        }

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertEquals("UPDATE `player_backpack` SET `name` = ?, `level` = ?, `locked` = ? WHERE `id` = ?",
                sql.getValue());
        verify(statement).setString(1, "renamed");
        verify(statement).setInt(2, 5);
        verify(statement).setObject(3, 0);
        verify(statement).setLong(4, 9L);
    }

    @Test
    public void testUpdateSelective_ReturnsZeroWhenNothingCanBeUpdated() throws SQLException {
        TestEntities.Token token = new TestEntities.Token();
        token.setId(UUID.randomUUID());

        try (SqlSession session = factory.openSession()) {
            assertEquals(0, session.updateSelective(token));
        }

        verify(statement, never()).executeUpdate();
    }

    @Test
    public void testUpdateSelective_RejectsEntityWithoutKey() {
        TestEntities.Backpack backpack = new TestEntities.Backpack();

        try (SqlSession session = factory.openSession()) {
            assertThrows(OrmException.class, () -> session.updateSelective(backpack));
        }
    }

    @Test
    public void testUpdateById_NullWrapperVersionFailsFast() {
        TestEntities.WrapperVersionRow row = new TestEntities.WrapperVersionRow();
        row.setId("w1");
        row.setName("first");
        // version intentionally left null

        try (SqlSession session = factory.openSession()) {
            OrmException exception = assertThrows(OrmException.class, () -> session.updateById(row));
            assertTrue(exception.getMessage().contains("null @Version field 'version'"));
        }
    }

    @Test
    public void testUpdateById_VersionIntOverflowFailsFast() {
        TestEntities.WrapperVersionRow row = new TestEntities.WrapperVersionRow();
        row.setId("w2");
        row.setName("first");
        row.setVersion(Integer.MAX_VALUE);

        try (SqlSession session = factory.openSession()) {
            OrmException exception = assertThrows(OrmException.class, () -> session.updateById(row));
            assertTrue(exception.getMessage().contains("overflowed"));
        }
    }

    @Test
    public void testInsert_NullWrapperVersionFailsFast() {
        TestEntities.WrapperVersionRow row = new TestEntities.WrapperVersionRow();
        row.setId("w3");
        row.setName("first");

        try (SqlSession session = factory.openSession()) {
            OrmException exception = assertThrows(OrmException.class, () -> session.insert(row));
            assertTrue(exception.getMessage().contains("before inserting"));
        }
    }

    @Test
    public void testInsertIgnore_DoesNotReadGeneratedKeys() throws SQLException {
        TestEntities.Backpack backpack = new TestEntities.Backpack();
        backpack.setName("conflicting");

        try (SqlSession session = factory.openSession()) {
            assertSame(backpack, session.insertIgnore(backpack));
        }

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertTrue(sql.getValue().startsWith("INSERT INTO `player_backpack`"));
        assertTrue(sql.getValue().endsWith(" ON DUPLICATE KEY UPDATE `id` = `id`"));
        verify(statement, never()).getGeneratedKeys();
        assertNull(backpack.getId());
    }

    @Test
    public void testDeleteById_BindsTheKey() throws SQLException {
        try (SqlSession session = factory.openSession()) {
            session.deleteById(TestEntities.Backpack.class, 9L);
        }

        verify(statement).setLong(1, 9L);
        verify(statement).executeUpdate();
    }

    @Test
    public void testDelete_AppliesTheCondition() throws SQLException {
        try (SqlSession session = factory.openSession()) {
            session.delete(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).lt(TestEntities.Backpack::getLevel, 1));
        }

        verify(statement).setObject(1, 1);
        verify(statement).executeUpdate();
    }

    @Test
    public void testBatchInsert_FlushesEveryConfiguredBatch() throws SQLException {
        when(statement.executeBatch()).thenReturn(new int[]{1, 1}, new int[]{1, 1}, new int[]{1});
        List<TestEntities.Home> homes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestEntities.Home home = new TestEntities.Home();
            home.setOwner(UUID.randomUUID());
            home.setWorld("world-" + i);
            homes.add(home);
        }

        try (SqlSession session = factory.openSession()) {
            assertEquals(5, session.batchInsert(homes));
        }

        verify(statement, times(5)).addBatch();
        verify(statement, times(3)).executeBatch();
        verify(connection).setAutoCommit(false);
        verify(connection).commit();
        verify(connection, times(2)).setAutoCommit(true);
        homes.forEach(home -> assertNotNull(home.getId()));
    }

    @Test
    public void testBatchInsert_DoesNotCommitInsideAnExistingTransaction() throws SQLException {
        when(connection.getAutoCommit()).thenReturn(false);
        when(statement.executeBatch()).thenReturn(new int[]{1});
        List<TestEntities.Home> homes = List.of(new TestEntities.Home());

        try (SqlSession session = factory.openSession(false)) {
            session.batchInsert(homes);
        }

        verify(connection, never()).commit();
    }

    @Test
    public void testBatchInsert_RollsBackWhenTheBatchFails() throws SQLException {
        when(statement.executeBatch()).thenThrow(new SQLException("constraint failed"));
        List<TestEntities.Home> homes = List.of(new TestEntities.Home());

        try (SqlSession session = factory.openSession()) {
            silently(() -> assertThrows(OrmException.class, () -> session.batchInsert(homes)));
        }

        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection, times(2)).setAutoCommit(true);
    }

    @Test
    public void testBatchInsert_RollsBackWhenBindingFails() throws SQLException {
        doThrow(new IllegalStateException("converter failed")).when(statement).setString(anyInt(), anyString());
        TestEntities.Home home = new TestEntities.Home();
        home.setOwner(UUID.randomUUID());
        home.setWorld("world");

        try (SqlSession session = factory.openSession()) {
            silently(() -> assertThrows(IllegalStateException.class, () -> session.batchInsert(List.of(home))));
        }

        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection, times(2)).setAutoCommit(true);
    }

    @Test
    public void testBatchInsert_CountsUnknownRowCountsAsOne() throws SQLException {
        when(statement.executeBatch()).thenReturn(
                new int[]{Statement.SUCCESS_NO_INFO, Statement.SUCCESS_NO_INFO});
        List<TestEntities.Home> homes = List.of(new TestEntities.Home(), new TestEntities.Home());

        try (SqlSession session = factory.openSession()) {
            assertEquals(2, session.batchInsert(homes));
        }
    }

    @Test
    public void testBatchInsert_ReturnsZeroForEmptyInput() {
        try (SqlSession session = factory.openSession()) {
            assertEquals(0, session.batchInsert(List.of()));
        }
    }

    @Test
    public void testUpsert_UsesTheDialectUpsertClause() throws SQLException {
        TestEntities.Home home = new TestEntities.Home();
        home.setWorld("world");

        try (SqlSession session = factory.openSession()) {
            session.upsert(home);
        }

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertTrue(sql.getValue().contains("ON DUPLICATE KEY UPDATE"));
        assertNotNull(home.getId());
    }

    @Test
    public void testCommit_IsRejectedInAutoCommitMode() throws SQLException {
        try (SqlSession session = factory.openSession()) {
            OrmException exception = assertThrows(OrmException.class, session::commit);
            assertTrue(exception.getMessage().contains("auto commit"));
        }

        verify(connection, never()).commit();
    }

    @Test
    public void testClose_RollsBackUncommittedWork() throws SQLException {
        when(connection.getAutoCommit()).thenReturn(false);

        SqlSession session = factory.openSession(false);
        session.close();

        verify(connection).rollback();
        verify(connection).close();
        assertTrue(session.isClosed());
    }

    @Test
    public void testClose_DoesNotRollBackAfterCommit() throws SQLException {
        when(connection.getAutoCommit()).thenReturn(false);

        SqlSession session = factory.openSession(false);
        session.commit();
        session.close();

        verify(connection, times(1)).commit();
        verify(connection, never()).rollback();
        verify(connection).close();
    }

    @Test
    public void testClosedSession_RejectsFurtherWork() {
        SqlSession session = factory.openSession();
        session.close();

        assertThrows(OrmException.class, session::commit);
        assertThrows(OrmException.class, session::rollback);
    }

    @Test
    public void testSelectList_WrapsSqlFailures() throws SQLException {
        when(connection.prepareStatement(contains("SELECT"))).thenThrow(new SQLException("no such table"));

        try (SqlSession session = factory.openSession()) {
            silently(() -> {
                OrmException exception = assertThrows(OrmException.class,
                        () -> session.selectList(TestEntities.Backpack.class, null));
                assertTrue(exception.getMessage().contains("no such table"));
            });
        }
    }

    @Test
    public void testExecute_BindsParametersAndReturnsAffectedRows() throws SQLException {
        when(statement.execute()).thenReturn(false);
        when(statement.getUpdateCount()).thenReturn(2);

        try (SqlSession session = factory.openSession()) {
            assertEquals(2, session.execute(
                    "UPDATE player_backpack SET level = ? WHERE owner = ?", 5, "steve"));
        }

        verify(connection).prepareStatement("UPDATE player_backpack SET level = ? WHERE owner = ?");
        verify(statement).setObject(1, 5);
        verify(statement).setObject(2, "steve");
        verify(statement).execute();
        verify(statement).getUpdateCount();
    }

    @Test
    public void testExecute_ReturnsZeroWhenTheDriverReportsNoUpdateCount() throws SQLException {
        when(statement.execute()).thenReturn(false);
        when(statement.getUpdateCount()).thenReturn(-1);

        try (SqlSession session = factory.openSession()) {
            assertEquals(0, session.execute("ALTER TABLE player_backpack ADD COLUMN note TEXT"));
        }

        verify(statement).execute();
        verify(statement).getUpdateCount();
    }

    @Test
    public void testExecute_WrapsSqlFailures() throws SQLException {
        when(connection.prepareStatement(anyString())).thenThrow(new SQLException("syntax error"));

        try (SqlSession session = factory.openSession()) {
            silently(() -> {
                OrmException exception = assertThrows(OrmException.class,
                        () -> session.execute("ALTER TABLE nope"));
                assertTrue(exception.getMessage().contains("syntax error"));
            });
        }
    }

    @Test
    public void testQueryForList_MapsRowsByColumnLabel() throws SQLException {
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(resultSet.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(2);
        when(metaData.getColumnLabel(1)).thenReturn("id");
        when(metaData.getColumnLabel(2)).thenReturn("name");
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn(1L, 2L);
        when(resultSet.getObject(2)).thenReturn("first", "second");

        try (SqlSession session = factory.openSession()) {
            List<Map<String, Object>> rows = session.queryForList(
                    "SELECT id, name FROM player_backpack WHERE level >= ?", 2);
            assertEquals(2, rows.size());
            assertEquals(1L, rows.get(0).get("id"));
            assertEquals("first", rows.get(0).get("name"));
            assertEquals(2L, rows.get(1).get("id"));
        }

        verify(statement).setObject(1, 2);
    }

    @Test
    public void testQuery_MapsRowsWithTheGivenRowMapper() throws SQLException {
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getString("name")).thenReturn("first", "second");

        try (SqlSession session = factory.openSession()) {
            List<String> names = session.query(
                    "SELECT name FROM player_backpack WHERE level >= ?",
                    rs -> rs.getString("name"), 2);
            assertEquals(List.of("first", "second"), names);
        }

        verify(statement).setObject(1, 2);
    }

    @Test
    public void testQueryForList_ReturnsAnEmptyListWhenNoRowsMatch() throws SQLException {
        when(resultSet.next()).thenReturn(false);

        try (SqlSession session = factory.openSession()) {
            assertTrue(session.queryForList("SELECT id FROM player_backpack").isEmpty());
        }
    }

    @Test
    public void testExecute_RejectsBlankSql() {
        try (SqlSession session = factory.openSession()) {
            assertThrows(IllegalArgumentException.class, () -> session.execute(" "));
        }
    }

    @Test
    public void testQuery_RejectsNullRowMapper() {
        try (SqlSession session = factory.openSession()) {
            assertThrows(IllegalArgumentException.class,
                    () -> session.query("SELECT 1", null));
        }
    }
}
