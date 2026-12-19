package com.floyd.core.database.orm;

import com.floyd.core.BaseTest;
import com.floyd.core.database.ConnectionProvider;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.orm.id.SnowflakeIdGenerator;
import com.floyd.core.database.orm.id.UuidIdGenerator;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;
import com.floyd.core.database.orm.session.SqlSession;
import com.floyd.core.database.orm.session.SqlSessionFactory;
import com.floyd.core.database.orm.session.TransactionTemplate;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end tests running the generated SQL against a real SQLite database.
 *
 * @author floyd
 */
public class OrmSqliteIntegrationTest extends BaseTest {

    @TempDir
    Path tempDir;

    private SqlSessionFactory factory;
    private TransactionTemplate transactions;

    @BeforeEach
    public void setUp() throws SQLException {
        String url = "jdbc:sqlite:" + tempDir.resolve("orm-test.db").toAbsolutePath();
        ConnectionProvider provider = new ConnectionProvider() {
            @Override
            public Connection getConnection() throws SQLException {
                return DriverManager.getConnection(url);
            }

            @Override
            public DatabaseType getType() {
                return DatabaseType.SQLITE;
            }
        };
        factory = new SqlSessionFactory(provider, new EntityMetaRegistry(), new UuidIdGenerator(),
                new SnowflakeIdGenerator(), 3);
        transactions = factory.transactionTemplate();

        try (Connection connection = provider.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE player_backpack (id INTEGER PRIMARY KEY AUTOINCREMENT, owner TEXT,"
                    + " name TEXT, level INTEGER, locked INTEGER, created_at INTEGER)");
            statement.execute("CREATE TABLE player_home (id INTEGER PRIMARY KEY, owner TEXT, world TEXT)");
            statement.execute("CREATE TABLE player_token (id TEXT PRIMARY KEY, value TEXT)");
            statement.execute("CREATE TABLE empty_row (id INTEGER PRIMARY KEY AUTOINCREMENT)");
            statement.execute("CREATE TABLE dated_row (id INTEGER PRIMARY KEY AUTOINCREMENT, happened_at INTEGER)");
            statement.execute("CREATE TABLE versioned_row (id TEXT PRIMARY KEY, name TEXT, version BIGINT NOT NULL)");
        }
    }

    @Test
    public void testInsert_GeneratesTheKeyAndRoundTripsEveryType() {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "main", 7, true);

        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        assertNotNull(backpack.getId());
        try (SqlSession session = factory.openSession()) {
            TestEntities.Backpack loaded = session.selectById(TestEntities.Backpack.class, backpack.getId());
            assertNotNull(loaded);
            assertEquals(backpack.getOwner(), loaded.getOwner());
            assertEquals("main", loaded.getName());
            assertEquals(7, loaded.getLevel());
            assertTrue(loaded.isLocked());
            assertEquals(backpack.getCreatedAt(), loaded.getCreatedAt());
        }
    }

    @Test
    public void testInsert_WorksForTablesWithOnlyAGeneratedKey() {
        TestEntities.EmptyRow row = new TestEntities.EmptyRow();

        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        assertNotNull(row.getId());
        assertEquals(1L, row.getId());
    }

    @Test
    public void testSelectList_AppliesConditionAndSort() {
        insertBackpack(1);
        insertBackpack(5);
        insertBackpack(9);

        try (SqlSession session = factory.openSession()) {
            List<TestEntities.Backpack> rows = session.selectList(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).ge(TestEntities.Backpack::getLevel, 5),
                    Sort.desc(TestEntities.Backpack.class, TestEntities.Backpack::getLevel));

            assertEquals(List.of(9, 5), rows.stream().map(TestEntities.Backpack::getLevel).toList());
        }
    }

    @Test
    public void testSelectList_SupportsNestedOrConditions() {
        insertBackpack(1);
        insertBackpack(5);
        insertBackpack(9);

        try (SqlSession session = factory.openSession()) {
            List<TestEntities.Backpack> rows = session.selectList(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class)
                            .lt(TestEntities.Backpack::getLevel, 2)
                            .or(Condition.where(TestEntities.Backpack.class)
                                    .gt(TestEntities.Backpack::getLevel, 8)));

            assertEquals(List.of(1, 9), rows.stream().map(TestEntities.Backpack::getLevel).toList());
        }
    }

    @Test
    public void testSelectOne_ReturnsTheOnlyMatch() {
        insertBackpack(3);

        try (SqlSession session = factory.openSession()) {
            TestEntities.Backpack row = session.selectOne(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getLevel, 3));

            assertNotNull(row);
            assertEquals(3, row.getLevel());
            assertNull(session.selectOne(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getLevel, 42)));
        }
    }

    @Test
    public void testUpdateById_PersistsEveryColumn() {
        TestEntities.Backpack backpack = insertBackpack(2);
        backpack.setName("renamed");
        backpack.setLevel(8);
        backpack.setLocked(false);

        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.updateById(backpack));
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.Backpack loaded = session.selectById(TestEntities.Backpack.class, backpack.getId());
            assertEquals("renamed", loaded.getName());
            assertEquals(8, loaded.getLevel());
            assertEquals(false, loaded.isLocked());
        }
    }

    @Test
    public void testUpdateById_ReturnsZeroForMissingRow() {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "ghost", 1, false);
        backpack.setId(999L);

        try (SqlSession session = factory.openSession()) {
            assertEquals(0, session.updateById(backpack));
        }
    }

    @Test
    public void testDeleteById_RemovesTheRow() {
        TestEntities.Backpack backpack = insertBackpack(4);

        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.deleteById(TestEntities.Backpack.class, backpack.getId()));
            assertNull(session.selectById(TestEntities.Backpack.class, backpack.getId()));
        }
    }

    @Test
    public void testDelete_AppliesTheCondition() {
        insertBackpack(1);
        insertBackpack(5);
        insertBackpack(9);

        try (SqlSession session = factory.openSession()) {
            assertEquals(2, session.delete(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).ge(TestEntities.Backpack::getLevel, 5)));
            assertEquals(1L, session.count(TestEntities.Backpack.class, null));
        }
    }

    @Test
    public void testCount_AppliesTheCondition() {
        insertBackpack(1);
        insertBackpack(5);
        insertBackpack(9);

        try (SqlSession session = factory.openSession()) {
            assertEquals(3L, session.count(TestEntities.Backpack.class, null));
            assertEquals(1L, session.count(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getLevel, 5)));
        }
    }

    @Test
    public void testBatchInsert_InsertsEveryRowInChunks() {
        List<TestEntities.Home> homes = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            TestEntities.Home home = new TestEntities.Home();
            home.setOwner(UUID.randomUUID());
            home.setWorld("world-" + i);
            homes.add(home);
        }

        try (SqlSession session = factory.openSession()) {
            assertEquals(10, session.batchInsert(homes));
        }

        try (SqlSession session = factory.openSession()) {
            assertEquals(10L, session.count(TestEntities.Home.class, null));
        }
        homes.forEach(home -> assertNotNull(home.getId()));
    }

    @Test
    public void testBatchInsert_IsAtomicWhenAStatementFails() {
        TestEntities.Home first = new TestEntities.Home();
        first.setId(777L);
        first.setOwner(UUID.randomUUID());
        first.setWorld("duplicate");
        TestEntities.Home second = new TestEntities.Home();
        second.setId(777L);
        second.setOwner(UUID.randomUUID());
        second.setWorld("duplicate");

        try (SqlSession session = factory.openSession()) {
            silently(() -> assertThrows(RuntimeException.class,
                    () -> session.batchInsert(List.of(first, second))));
            assertEquals(0L, session.count(TestEntities.Home.class, null));
        }
    }

    @Test
    public void testUuidPrimaryKey_RoundTrips() {
        TestEntities.Token token = new TestEntities.Token();
        token.setValue("secret");

        try (SqlSession session = factory.openSession()) {
            session.insert(token);
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.Token loaded = session.selectById(TestEntities.Token.class, token.getId());
            assertNotNull(loaded);
            assertEquals("secret", loaded.getValue());
        }
    }

    @Test
    public void testSnowflakePrimaryKey_UpsertInsertsThenUpdates() {
        TestEntities.Home home = new TestEntities.Home();
        home.setOwner(UUID.randomUUID());
        home.setWorld("overworld");

        try (SqlSession session = factory.openSession()) {
            session.upsert(home);
        }

        home.setWorld("nether");
        try (SqlSession session = factory.openSession()) {
            session.upsert(home);
            assertEquals(1L, session.count(TestEntities.Home.class, null));
            assertEquals("nether", session.selectById(TestEntities.Home.class, home.getId()).getWorld());
        }
    }

    @Test
    public void testTransaction_CommitsOnSuccess() {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "committed", 1, false);

        transactions.run(session -> session.insert(backpack));

        try (SqlSession session = factory.openSession()) {
            assertEquals(1L, session.count(TestEntities.Backpack.class, null));
        }
    }

    @Test
    public void testTransaction_RollsBackOnFailure() {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "rolled-back", 1, false);

        assertThrows(IllegalStateException.class, () -> transactions.execute(session -> {
            session.insert(backpack);
            throw new IllegalStateException("boom");
        }));

        try (SqlSession session = factory.openSession()) {
            assertEquals(0L, session.count(TestEntities.Backpack.class, null));
        }
    }

    @Test
    public void testNestedTransaction_RollsBackOnlyTheInnerBlock() {
        TestEntities.Backpack kept = backpack(UUID.randomUUID(), "kept", 1, false);
        TestEntities.Backpack discarded = backpack(UUID.randomUUID(), "discarded", 2, false);

        transactions.execute(outer -> {
            outer.insert(kept);
            assertThrows(IllegalStateException.class, () -> transactions.execute(inner -> {
                inner.insert(discarded);
                throw new IllegalStateException("inner");
            }));
            return null;
        });

        try (SqlSession session = factory.openSession()) {
            assertEquals(1L, session.count(TestEntities.Backpack.class, null));
            assertNull(session.selectById(TestEntities.Backpack.class, discarded.getId()));
        }
    }

    @Test
    public void testTransaction_KeepsWorkAfterTheOuterBlockCompletes() {
        String world = transactions.execute(session -> {
            TestEntities.Home home = new TestEntities.Home();
            home.setOwner(UUID.randomUUID());
            home.setWorld("world");
            session.insert(home);
            return home.getWorld();
        });

        assertEquals("world", world);
        try (SqlSession session = factory.openSession()) {
            assertEquals(1L, session.count(TestEntities.Home.class, null));
        }
    }

    @Test
    public void testInsert_StoresInstantWithMillisecondPrecision() {
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "instant", 1, false);
        backpack.setCreatedAt(createdAt);

        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        try (SqlSession session = factory.openSession()) {
            assertEquals(createdAt, session.selectById(TestEntities.Backpack.class, backpack.getId()).getCreatedAt());
        }
    }

    @Test
    public void testInsert_RoundTripsJavaUtilDate() {
        Date happenedAt = Date.from(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        TestEntities.DatedRow row = new TestEntities.DatedRow();
        row.setHappenedAt(happenedAt);

        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.DatedRow loaded = session.selectById(TestEntities.DatedRow.class, row.getId());
            assertEquals(happenedAt, loaded.getHappenedAt());
        }
    }

    @Test
    public void testSelectList_MatchesJavaUtilDateColumn() {
        TestEntities.DatedRow row = new TestEntities.DatedRow();
        row.setHappenedAt(Date.from(Instant.now().truncatedTo(ChronoUnit.MILLIS)));
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        try (SqlSession session = factory.openSession()) {
            List<TestEntities.DatedRow> rows = session.selectList(TestEntities.DatedRow.class,
                    Condition.where(TestEntities.DatedRow.class)
                            .eq(TestEntities.DatedRow::getHappenedAt, row.getHappenedAt()));

            assertEquals(1, rows.size());
        }
    }

    @Test
    public void testSelectList_MatchesUuidColumn() {
        UUID owner = UUID.randomUUID();
        TestEntities.Backpack backpack = backpack(owner, "uuid-match", 1, false);
        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        try (SqlSession session = factory.openSession()) {
            List<TestEntities.Backpack> rows = session.selectList(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getOwner, owner));

            assertEquals(1, rows.size());
            assertEquals(backpack.getId(), rows.getFirst().getId());
        }
    }

    @Test
    public void testSelectList_MatchesInstantColumn() {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "instant-match", 1, false);
        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        try (SqlSession session = factory.openSession()) {
            List<TestEntities.Backpack> rows = session.selectList(TestEntities.Backpack.class,
                    Condition.where(TestEntities.Backpack.class)
                            .eq(TestEntities.Backpack::getCreatedAt, backpack.getCreatedAt()));

            assertEquals(1, rows.size());
        }
    }

    @Test
    public void testUpdateSelective_LeavesNullFieldsUntouched() {
        UUID owner = UUID.randomUUID();
        TestEntities.Backpack backpack = backpack(owner, "keep", 3, false);
        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.Backpack loaded = session.selectById(TestEntities.Backpack.class, backpack.getId());
            loaded.setName(null);
            loaded.setOwner(null);
            loaded.setLevel(9);
            assertEquals(1, session.updateSelective(loaded));
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.Backpack reloaded = session.selectById(TestEntities.Backpack.class, backpack.getId());
            assertEquals("keep", reloaded.getName());
            assertEquals(owner, reloaded.getOwner());
            assertEquals(9, reloaded.getLevel());
        }
    }

    @Test
    public void testUpdateById_StillWritesNullFields() {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "clear-me", 3, false);
        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.Backpack loaded = session.selectById(TestEntities.Backpack.class, backpack.getId());
            loaded.setName(null);
            assertEquals(1, session.updateById(loaded));
        }

        try (SqlSession session = factory.openSession()) {
            assertNull(session.selectById(TestEntities.Backpack.class, backpack.getId()).getName());
        }
    }

    @Test
    public void testInsertIgnore_SkipsTheConflictingRow() {
        TestEntities.Home first = new TestEntities.Home();
        first.setId(888L);
        first.setOwner(UUID.randomUUID());
        first.setWorld("first");
        TestEntities.Home conflicting = new TestEntities.Home();
        conflicting.setId(888L);
        conflicting.setOwner(UUID.randomUUID());
        conflicting.setWorld("second");

        try (SqlSession session = factory.openSession()) {
            session.insert(first);
            session.insertIgnore(conflicting);
        }

        try (SqlSession session = factory.openSession()) {
            assertEquals(1L, session.count(TestEntities.Home.class, null));
            assertEquals("first", session.selectById(TestEntities.Home.class, 888L).getWorld());
        }
    }

    @Test
    public void testUpdateById_VersionedEntityIncrementsTheVersion() {
        TestEntities.VersionedRow row = versionedRow("v1", "first");
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }
        assertEquals(1L, row.getVersion());

        try (SqlSession session = factory.openSession()) {
            TestEntities.VersionedRow loaded = session.selectById(TestEntities.VersionedRow.class, "v1");
            loaded.setName("second");
            assertEquals(1, session.updateById(loaded));
            assertEquals(2L, loaded.getVersion());
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.VersionedRow reloaded = session.selectById(TestEntities.VersionedRow.class, "v1");
            assertEquals("second", reloaded.getName());
            assertEquals(2L, reloaded.getVersion());
        }
    }

    @Test
    public void testUpdateById_StaleVersionIsRejectedAndLeavesTheRowUntouched() {
        TestEntities.VersionedRow row = versionedRow("v2", "first");
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        // Two sessions load the same version, then both try to update
        TestEntities.VersionedRow first;
        try (SqlSession session = factory.openSession()) {
            first = session.selectById(TestEntities.VersionedRow.class, "v2");
        }
        TestEntities.VersionedRow second;
        try (SqlSession session = factory.openSession()) {
            second = session.selectById(TestEntities.VersionedRow.class, "v2");
        }

        first.setName("winner");
        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.updateById(first));
        }

        second.setName("loser");
        try (SqlSession session = factory.openSession()) {
            assertEquals(0, session.updateById(second));
        }

        try (SqlSession session = factory.openSession()) {
            TestEntities.VersionedRow reloaded = session.selectById(TestEntities.VersionedRow.class, "v2");
            assertEquals("winner", reloaded.getName());
            assertEquals(2L, reloaded.getVersion());
        }
    }

    @Test
    public void testUpdateSelective_VersionedEntityAlsoChecksTheVersion() {
        TestEntities.VersionedRow row = versionedRow("v3", "first");
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        TestEntities.VersionedRow loaded;
        try (SqlSession session = factory.openSession()) {
            loaded = session.selectById(TestEntities.VersionedRow.class, "v3");
        }
        loaded.setName("selective");
        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.updateSelective(loaded));
            assertEquals(2L, loaded.getVersion());
        }
    }

    @Test
    public void testUpdateById_RollbackKeepsTheInMemoryVersionAndTheRow() {
        TestEntities.VersionedRow row = versionedRow("v4", "first");
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        TestEntities.VersionedRow loaded;
        try (SqlSession session = factory.openSession()) {
            loaded = session.selectById(TestEntities.VersionedRow.class, "v4");
        }
        loaded.setName("second");

        assertThrows(IllegalStateException.class, () -> transactions.run(session -> {
            assertEquals(1, session.updateById(loaded));
            throw new IllegalStateException("boom");
        }));
        // The deferred bump is discarded, so the instance still carries the committed version
        assertEquals(1L, loaded.getVersion());

        try (SqlSession session = factory.openSession()) {
            TestEntities.VersionedRow reloaded = session.selectById(TestEntities.VersionedRow.class, "v4");
            assertEquals("first", reloaded.getName());
            assertEquals(1L, reloaded.getVersion());
        }
    }

    @Test
    public void testUpdateById_CommitInsideTransactionAdvancesTheInMemoryVersion() {
        TestEntities.VersionedRow row = versionedRow("v5", "first");
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        TestEntities.VersionedRow loaded;
        try (SqlSession session = factory.openSession()) {
            loaded = session.selectById(TestEntities.VersionedRow.class, "v5");
        }
        loaded.setName("second");

        transactions.run(session -> assertEquals(1, session.updateById(loaded)));

        assertEquals(2L, loaded.getVersion());
        try (SqlSession session = factory.openSession()) {
            TestEntities.VersionedRow reloaded = session.selectById(TestEntities.VersionedRow.class, "v5");
            assertEquals("second", reloaded.getName());
            assertEquals(2L, reloaded.getVersion());
        }
    }

    @Test
    public void testUpdateById_ReusingTheInstanceInsideATransactionKeepsAdvancing() {
        TestEntities.VersionedRow row = versionedRow("v6", "first");
        try (SqlSession session = factory.openSession()) {
            session.insert(row);
        }

        TestEntities.VersionedRow loaded;
        try (SqlSession session = factory.openSession()) {
            loaded = session.selectById(TestEntities.VersionedRow.class, "v6");
        }

        transactions.run(session -> {
            loaded.setName("second");
            assertEquals(1, session.updateById(loaded));
            loaded.setName("third");
            assertEquals(1, session.updateById(loaded));
        });

        assertEquals(3L, loaded.getVersion());
        try (SqlSession session = factory.openSession()) {
            TestEntities.VersionedRow reloaded = session.selectById(TestEntities.VersionedRow.class, "v6");
            assertEquals("third", reloaded.getName());
            assertEquals(3L, reloaded.getVersion());
        }
    }

    @Test
    public void testExecute_ExecutesRawSqlAndReturnsTheAffectedRowCount() {
        try (SqlSession session = factory.openSession()) {
            assertEquals(1, session.execute(
                    "INSERT INTO player_home (id, owner, world) VALUES (?, ?, ?)", 501L, "owner", "world"));
            assertEquals(1, session.execute(
                    "UPDATE player_home SET world = ? WHERE id = ?", "nether", 501L));
            assertEquals(0, session.execute(
                    "DELETE FROM player_home WHERE id = ?", 999L));
        }

        try (SqlSession session = factory.openSession()) {
            assertEquals(1L, session.count(TestEntities.Home.class,
                    Condition.where(TestEntities.Home.class).eq(TestEntities.Home::getId, 501L)));
        }
    }

    @Test
    public void testExecute_JoinsTheEnclosingTransaction() {
        assertThrows(IllegalStateException.class, () -> transactions.run(session -> {
            session.execute("INSERT INTO player_home (id, owner, world) VALUES (?, ?, ?)",
                    502L, "owner", "world");
            throw new IllegalStateException("boom");
        }));

        try (SqlSession session = factory.openSession()) {
            assertEquals(0L, session.count(TestEntities.Home.class, null));
        }
    }

    @Test
    public void testQueryForList_ReturnsColumnLabelKeyedRows() {
        try (SqlSession session = factory.openSession()) {
            session.execute("INSERT INTO player_home (id, owner, world) VALUES (?, ?, ?)",
                    1L, "owner", "world-1");
            session.execute("INSERT INTO player_home (id, owner, world) VALUES (?, ?, ?)",
                    2L, "owner", null);

            List<Map<String, Object>> rows = session.queryForList(
                    "SELECT id AS player_id, world FROM player_home ORDER BY id");

            assertEquals(2, rows.size());
            assertTrue(rows.get(0).containsKey("player_id"));
            assertEquals(1, ((Number) rows.get(0).get("player_id")).intValue());
            assertEquals("world-1", rows.get(0).get("world"));
            assertTrue(rows.get(1).containsKey("world"));
            assertNull(rows.get(1).get("world"));
        }
    }

    @Test
    public void testQuery_MapsRowsWithTheGivenRowMapper() {
        try (SqlSession session = factory.openSession()) {
            session.execute("INSERT INTO player_home (id, owner, world) VALUES (?, ?, ?)",
                    1L, "owner", "world-1");
            session.execute("INSERT INTO player_home (id, owner, world) VALUES (?, ?, ?)",
                    2L, "owner", "world-2");

            List<String> worlds = session.query(
                    "SELECT world FROM player_home ORDER BY id", resultSet -> resultSet.getString(1));

            assertEquals(List.of("world-1", "world-2"), worlds);
        }
    }

    private TestEntities.VersionedRow versionedRow(String id, String name) {
        TestEntities.VersionedRow row = new TestEntities.VersionedRow();
        row.setId(id);
        row.setName(name);
        row.setVersion(1L);
        return row;
    }

    private TestEntities.Backpack insertBackpack(int level) {
        TestEntities.Backpack backpack = backpack(UUID.randomUUID(), "backpack-" + level, level, false);
        try (SqlSession session = factory.openSession()) {
            session.insert(backpack);
        }
        return backpack;
    }

    private static TestEntities.Backpack backpack(UUID owner, String name, int level, boolean locked) {
        TestEntities.Backpack backpack = new TestEntities.Backpack();
        backpack.setOwner(owner);
        backpack.setName(name);
        backpack.setLevel(level);
        backpack.setLocked(locked);
        backpack.setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        return backpack;
    }
}
