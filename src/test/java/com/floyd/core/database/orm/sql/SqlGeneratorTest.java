package com.floyd.core.database.orm.sql;

import com.floyd.core.database.orm.dialect.MySqlDialect;
import com.floyd.core.database.orm.dialect.PostgreSqlDialect;
import com.floyd.core.database.orm.dialect.SqlAndParams;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.dialect.SqliteDialect;
import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.database.orm.meta.ColumnMeta;
import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.query.Condition;
import com.floyd.core.database.orm.query.Sort;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class SqlGeneratorTest {

    private final EntityMetaRegistry registry = new EntityMetaRegistry();
    private final EntityMeta<TestEntities.Backpack> backpack = registry.require(TestEntities.Backpack.class);
    private final EntityMeta<TestEntities.Home> home = registry.require(TestEntities.Home.class);
    private final EntityMeta<TestEntities.EmptyRow> emptyRow = registry.require(TestEntities.EmptyRow.class);
    private final MySqlDialect mySql = new MySqlDialect();
    private final PostgreSqlDialect postgreSql = new PostgreSqlDialect();
    private final SqliteDialect sqlite = new SqliteDialect();

    @Test
    public void testSelect_WithoutConditionOrSort() {
        SqlAndParams sql = SqlGenerator.select(backpack, null, null, mySql);

        assertEquals("SELECT `id`, `owner`, `name`, `level`, `locked`, `created_at` FROM `player_backpack`",
                sql.sql());
        assertEquals(0, sql.params().length);
    }

    @Test
    public void testSelect_WithConditionAndSort() {
        UUID owner = UUID.randomUUID();
        SqlAndParams sql = SqlGenerator.select(backpack,
                Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getOwner, owner),
                Sort.desc(TestEntities.Backpack.class, TestEntities.Backpack::getId),
                mySql);

        assertEquals("SELECT `id`, `owner`, `name`, `level`, `locked`, `created_at` FROM `player_backpack`"
                + " WHERE `owner` = ? ORDER BY `id` DESC", sql.sql());
        assertArrayEquals(new Object[]{owner.toString()}, sql.params());
    }

    @Test
    public void testSelect_QuotesSchemaQualifiedTable() {
        SqlAndParams sql = SqlGenerator.select(backpack, null, null, postgreSql);

        assertEquals("SELECT \"id\", \"owner\", \"name\", \"level\", \"locked\", \"created_at\""
                + " FROM \"player_backpack\"", sql.sql());
    }

    @Test
    public void testSelectOne_LimitsTheResultToTwoRows() {
        SqlAndParams sql = SqlGenerator.selectOne(backpack,
                Condition.where(TestEntities.Backpack.class).ge(TestEntities.Backpack::getLevel, 2), mySql);

        assertEquals("SELECT `id`, `owner`, `name`, `level`, `locked`, `created_at` FROM `player_backpack`"
                + " WHERE `level` >= ? LIMIT 2", sql.sql());
        assertArrayEquals(new Object[]{2}, sql.params());
    }

    @Test
    public void testCount_AppliesCondition() {
        SqlAndParams sql = SqlGenerator.count(backpack,
                Condition.where(TestEntities.Backpack.class).ge(TestEntities.Backpack::getLevel, 3), mySql);

        assertEquals("SELECT COUNT(1) FROM `player_backpack` WHERE `level` >= ?", sql.sql());
        assertArrayEquals(new Object[]{3}, sql.params());
    }

    @Test
    public void testInsert_BindsEveryInsertableColumn() {
        InsertPlan plan = SqlGenerator.insert(backpack, mySql);

        assertEquals("INSERT INTO `player_backpack` (`owner`, `name`, `level`, `locked`, `created_at`)"
                + " VALUES (?, ?, ?, ?, ?)", plan.sql());
        assertEquals(List.of("owner", "name", "level", "locked", "createdAt"),
                plan.columns().stream().map(ColumnMeta::property).toList());
    }

    @Test
    public void testInsert_FallsBackToDefaultValuesForGeneratedOnlyTable() {
        assertEquals("INSERT INTO `empty_row` () VALUES ()", SqlGenerator.insert(emptyRow, mySql).sql());
        assertEquals("INSERT INTO \"empty_row\" DEFAULT VALUES", SqlGenerator.insert(emptyRow, postgreSql).sql());
        assertTrue(SqlGenerator.insert(emptyRow, sqlite).columns().isEmpty());
    }

    @Test
    public void testUpdateById_SetsEveryUpdatableColumnAndTheKey() {
        UpdatePlan plan = SqlGenerator.updateById(backpack, mySql);

        assertEquals("UPDATE `player_backpack` SET `owner` = ?, `name` = ?, `level` = ?, `locked` = ?,"
                + " `created_at` = ? WHERE `id` = ?", plan.sql());
        assertEquals(5, plan.columns().size());
    }

    @Test
    public void testUpdate_WithExplicitColumnSubset() {
        List<ColumnMeta> columns = List.of(backpack.requireColumn("level"), backpack.requireColumn("name"));

        UpdatePlan plan = SqlGenerator.update(backpack, columns, mySql);

        assertEquals("UPDATE `player_backpack` SET `level` = ?, `name` = ? WHERE `id` = ?", plan.sql());
        assertEquals(List.of("level", "name"), plan.columns().stream().map(ColumnMeta::property).toList());
    }

    @Test
    public void testUpdate_RejectsEmptyColumnList() {
        assertThrows(IllegalArgumentException.class, () -> SqlGenerator.update(backpack, List.of(), mySql));
    }

    @Test
    public void testInsertIgnore_MySqlUsesANoOpOnDuplicateKey() {
        assertEquals("INSERT INTO `player_home` (`id`, `owner`, `world`) VALUES (?, ?, ?)"
                + " ON DUPLICATE KEY UPDATE `id` = `id`", SqlGenerator.insertIgnore(home, mySql).sql());
    }

    @Test
    public void testInsertIgnore_PostgresAppendsDoNothing() {
        assertEquals("INSERT INTO \"player_home\" (\"id\", \"owner\", \"world\") VALUES (?, ?, ?)"
                + " ON CONFLICT DO NOTHING", SqlGenerator.insertIgnore(home, postgreSql).sql());
    }

    @Test
    public void testInsertIgnore_RejectsTableWithoutInsertableColumn() {
        OrmException exception = assertThrows(OrmException.class,
                () -> SqlGenerator.insertIgnore(emptyRow, mySql));

        assertTrue(exception.getMessage().contains("no insertable column"));
    }

    @Test
    public void testDeleteById_BindsTheKey() {
        SqlAndParams sql = SqlGenerator.deleteById(backpack, 7L, mySql);

        assertEquals("DELETE FROM `player_backpack` WHERE `id` = ?", sql.sql());
        assertArrayEquals(new Object[]{7L}, sql.params());
    }

    @Test
    public void testDelete_WithCondition() {
        SqlAndParams sql = SqlGenerator.delete(backpack,
                Condition.where(TestEntities.Backpack.class).lt(TestEntities.Backpack::getLevel, 1), mySql);

        assertEquals("DELETE FROM `player_backpack` WHERE `level` < ?", sql.sql());
        assertArrayEquals(new Object[]{1}, sql.params());
    }

    @Test
    public void testDelete_RejectsEmptyCondition() {
        assertThrows(IllegalArgumentException.class, () -> SqlGenerator.delete(backpack, null, mySql));
        assertThrows(IllegalArgumentException.class,
                () -> SqlGenerator.delete(backpack, Condition.where(TestEntities.Backpack.class), mySql));
    }

    @Test
    public void testUpsert_MySqlUsesOnDuplicateKeyUpdate() {
        InsertPlan plan = SqlGenerator.upsert(home, mySql);

        assertEquals("INSERT INTO `player_home` (`id`, `owner`, `world`) VALUES (?, ?, ?)"
                + " ON DUPLICATE KEY UPDATE `owner` = VALUES(`owner`), `world` = VALUES(`world`)", plan.sql());
        assertEquals(List.of("id", "owner", "world"), plan.columns().stream().map(ColumnMeta::property).toList());
    }

    @Test
    public void testUpsert_PostgresUsesOnConflict() {
        InsertPlan plan = SqlGenerator.upsert(home, postgreSql);

        assertEquals("INSERT INTO \"player_home\" (\"id\", \"owner\", \"world\") VALUES (?, ?, ?)"
                + " ON CONFLICT (\"id\") DO UPDATE SET \"owner\" = EXCLUDED.\"owner\","
                + " \"world\" = EXCLUDED.\"world\"", plan.sql());
    }

    @Test
    public void testUpsert_SqliteUsesOnConflict() {
        InsertPlan plan = SqlGenerator.upsert(home, sqlite);

        assertTrue(plan.sql().contains("ON CONFLICT (\"id\") DO UPDATE SET"));
    }

    @Test
    public void testUpsert_RejectsAutoGeneratedKey() {
        OrmException exception = assertThrows(OrmException.class, () -> SqlGenerator.upsert(backpack, mySql));
        assertTrue(exception.getMessage().contains("auto generated primary key"));
    }

    @Test
    public void testQuoteQualified_QuotesEachPart() {
        SqlDialect dialect = new PostgreSqlDialect();

        assertEquals("\"game\".\"player_backpack\"", dialect.quoteQualified("game.player_backpack"));
    }

    @Test
    public void testUpdateById_VersionedEntityBumpsAndFiltersOnTheVersion() {
        EntityMeta<TestEntities.VersionedRow> versioned = registry.require(TestEntities.VersionedRow.class);

        UpdatePlan mySqlPlan = SqlGenerator.updateById(versioned, mySql);
        assertEquals("UPDATE `versioned_row` SET `name` = ?, `version` = `version` + 1"
                + " WHERE `id` = ? AND `version` = ?", mySqlPlan.sql());
        assertEquals(List.of("name"), mySqlPlan.columns().stream().map(ColumnMeta::property).toList());
        assertTrue(mySqlPlan.isVersioned());

        UpdatePlan pgPlan = SqlGenerator.updateById(versioned, postgreSql);
        assertEquals("UPDATE \"versioned_row\" SET \"name\" = ?, \"version\" = \"version\" + 1"
                + " WHERE \"id\" = ? AND \"version\" = ?", pgPlan.sql());
    }

    @Test
    public void testUpdateById_NonVersionedEntityHasNoVersionFilter() {
        UpdatePlan plan = SqlGenerator.updateById(backpack, mySql);

        assertFalse(plan.isVersioned());
        assertFalse(plan.sql().contains("`version`"));
    }

    @Test
    public void testInsert_VersionColumnIsInsertable() {
        EntityMeta<TestEntities.VersionedRow> versioned = registry.require(TestEntities.VersionedRow.class);
        InsertPlan plan = SqlGenerator.insert(versioned, mySql);

        assertEquals("INSERT INTO `versioned_row` (`id`, `name`, `version`) VALUES (?, ?, ?)", plan.sql());
    }

    @Test
    public void testUpsert_RejectsVersionedEntity() {
        EntityMeta<TestEntities.VersionedRow> versioned = registry.require(TestEntities.VersionedRow.class);
        OrmException exception = assertThrows(OrmException.class,
                () -> SqlGenerator.upsert(versioned, mySql));
        assertTrue(exception.getMessage().contains("use updateById instead"));
    }
}
