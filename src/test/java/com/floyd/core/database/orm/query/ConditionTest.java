package com.floyd.core.database.orm.query;

import com.floyd.core.database.orm.dialect.MySqlDialect;
import com.floyd.core.database.orm.dialect.PostgreSqlDialect;
import com.floyd.core.database.orm.dialect.SqlAndParams;
import com.floyd.core.database.orm.exception.EntityMappingException;
import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class ConditionTest {

    private final EntityMetaRegistry registry = new EntityMetaRegistry();
    private final EntityMeta<TestEntities.Backpack> meta = registry.require(TestEntities.Backpack.class);
    private final MySqlDialect mySql = new MySqlDialect();

    @Test
    public void testEq_RendersQuotedColumnAndParameter() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getLevel, 5).toSql(meta, mySql);

        assertEquals("`level` = ?", sql.sql());
        assertArrayEquals(new Object[]{5}, sql.params());
    }

    @Test
    public void testEq_ResolvesEntityEvenWhenContextClassLoaderCannotSeeIt() throws Exception {
        // 模拟 Bukkit 主线程：上下文类加载器看不到插件类，方法引用仍应能解析
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        thread.setContextClassLoader(new java.net.URLClassLoader(new java.net.URL[0], null));
        try {
            SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                    .eq(TestEntities.Backpack::getLevel, 7).toSql(meta, mySql);

            assertEquals("`level` = ?", sql.sql());
            assertArrayEquals(new Object[]{7}, sql.params());
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    public void testComparisonOperators_RenderTheirOperator() {
        assertEquals("`level` <> ?", Condition.where(TestEntities.Backpack.class).ne(TestEntities.Backpack::getLevel, 1).toSql(meta, mySql).sql());
        assertEquals("`level` > ?", Condition.where(TestEntities.Backpack.class).gt(TestEntities.Backpack::getLevel, 1).toSql(meta, mySql).sql());
        assertEquals("`level` >= ?", Condition.where(TestEntities.Backpack.class).ge(TestEntities.Backpack::getLevel, 1).toSql(meta, mySql).sql());
        assertEquals("`level` < ?", Condition.where(TestEntities.Backpack.class).lt(TestEntities.Backpack::getLevel, 1).toSql(meta, mySql).sql());
        assertEquals("`level` <= ?", Condition.where(TestEntities.Backpack.class).le(TestEntities.Backpack::getLevel, 1).toSql(meta, mySql).sql());
        assertEquals("`name` LIKE ?", Condition.where(TestEntities.Backpack.class).like(TestEntities.Backpack::getName, "%a%")
                .toSql(meta, mySql).sql());
    }

    @Test
    public void testIsNull_RendersWithoutParameters() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).isNull(TestEntities.Backpack::getCreatedAt).toSql(meta, mySql);

        assertEquals("`created_at` IS NULL", sql.sql());
        assertEquals(0, sql.params().length);
        assertEquals("`created_at` IS NOT NULL",
                Condition.where(TestEntities.Backpack.class).isNotNull(TestEntities.Backpack::getCreatedAt).toSql(meta, mySql).sql());
    }

    @Test
    public void testBetween_RendersTwoParameters() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).between(TestEntities.Backpack::getLevel, 1, 10).toSql(meta, mySql);

        assertEquals("`level` BETWEEN ? AND ?", sql.sql());
        assertArrayEquals(new Object[]{1, 10}, sql.params());
    }

    @Test
    public void testIn_RendersOnePlaceholderPerValue() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).in(TestEntities.Backpack::getLevel, List.of(1, 2, 3))
                .toSql(meta, mySql);

        assertEquals("`level` IN (?, ?, ?)", sql.sql());
        assertArrayEquals(new Object[]{1, 2, 3}, sql.params());
    }

    @Test
    public void testIn_WithEmptyCollectionNeverMatches() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).in(TestEntities.Backpack::getLevel, List.of()).toSql(meta, mySql);

        assertEquals("1 = 0", sql.sql());
        assertEquals(0, sql.params().length);
    }

    @Test
    public void testNotIn_WithEmptyCollectionIsRejected() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> Condition.where(TestEntities.Backpack.class)
                        .notIn(TestEntities.Backpack::getLevel, List.of()));

        assertTrue(exception.getMessage().contains("must not be empty"));
    }

    @Test
    public void testMultipleCriteria_AreJoinedWithAndInOrder() {
        UUID owner = UUID.randomUUID();
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getOwner, owner)
                .ge(TestEntities.Backpack::getLevel, 5)
                .toSql(meta, mySql);

        assertEquals("`owner` = ? AND `level` >= ?", sql.sql());
        assertArrayEquals(new Object[]{owner.toString(), 5}, sql.params());
    }

    @Test
    public void testOr_ChangesTheConnectorOfTheNextCriterion() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getLevel, 1)
                .or()
                .eq(TestEntities.Backpack::getLevel, 2)
                .toSql(meta, mySql);

        assertEquals("`level` = ? OR `level` = ?", sql.sql());
    }

    @Test
    public void testOr_IsResetWhenTheNestedConditionIsEmpty() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getLevel, 1)
                .or()
                .and(Condition.where(TestEntities.Backpack.class))
                .eq(TestEntities.Backpack::getName, "x")
                .toSql(meta, mySql);

        assertEquals("`level` = ? AND `name` = ?", sql.sql());
    }

    @Test
    public void testOr_OnEmptyConditionIsIgnoredForTheFirstCriterion() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .or()
                .eq(TestEntities.Backpack::getLevel, 1)
                .toSql(meta, mySql);

        assertEquals("`level` = ?", sql.sql());
    }

    @Test
    public void testNestedGroup_IsWrappedInParentheses() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getLevel, 1)
                .or(Condition.where(TestEntities.Backpack.class)
                        .eq(TestEntities.Backpack::getName, "a")
                        .eq(TestEntities.Backpack::isLocked, true))
                .toSql(meta, mySql);

        assertEquals("`level` = ? OR (`name` = ? AND `locked` = ?)", sql.sql());
        assertArrayEquals(new Object[]{1, "a", 1}, sql.params());
    }

    @Test
    public void testAnd_IgnoresEmptyNestedCondition() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getLevel, 1)
                .and(Condition.where(TestEntities.Backpack.class))
                .toSql(meta, mySql);

        assertEquals("`level` = ?", sql.sql());
    }

    @Test
    public void testRaw_WrapsTheFragmentAndKeepsParameterOrder() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .raw("LOWER(`name`) = ?", "floyd")
                .eq(TestEntities.Backpack::getLevel, 2)
                .toSql(meta, mySql);

        assertEquals("(LOWER(`name`) = ?) AND `level` = ?", sql.sql());
        assertArrayEquals(new Object[]{"floyd", 2}, sql.params());
    }

    @Test
    public void testEmptyCondition_RendersNothing() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).toSql(meta, mySql);

        assertTrue(Condition.where(TestEntities.Backpack.class).isEmpty());
        assertEquals("", sql.sql());
        assertEquals(0, sql.params().length);
    }

    @Test
    public void testToSql_UsesDialectQuoting() {
        SqlAndParams sql = Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getLevel, 5)
                .toSql(meta, new PostgreSqlDialect());

        assertEquals("\"level\" = ?", sql.sql());
    }

    @Test
    public void testToSql_ThrowsWhenConditionBelongsToAnotherEntity() {
        EntityMappingException exception = assertThrows(EntityMappingException.class,
                () -> Condition.where(TestEntities.Token.class)
                        .eq(TestEntities.Token::getValue, "x")
                        .toSql(meta, mySql));
        assertTrue(exception.getMessage().contains("cannot be applied"));
    }

    @Test
    public void testRaw_RejectsBlankFragment() {
        assertThrows(IllegalArgumentException.class, () -> Condition.where(TestEntities.Backpack.class).raw("  "));
    }

    @Test
    public void testEq_ConvertsUuidToCanonicalString() {
        UUID owner = UUID.randomUUID();

        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getOwner, owner)
                .toSql(meta, mySql);

        assertArrayEquals(new Object[]{owner.toString()}, sql.params());
    }

    @Test
    public void testEq_ConvertsEnumToItsName() {
        EntityMeta<TestEntities.StateRow> stateMeta = registry.require(TestEntities.StateRow.class);

        SqlAndParams sql = Condition.where(TestEntities.StateRow.class)
                .eq(TestEntities.StateRow::getState, TestEntities.Switch.ON)
                .toSql(stateMeta, mySql);

        assertArrayEquals(new Object[]{"ON"}, sql.params());
    }

    @Test
    public void testEq_ConvertsInstantToTimestamp() {
        Instant createdAt = Instant.parse("2026-12-10T08:00:00Z");

        SqlAndParams sql = Condition.where(TestEntities.Backpack.class)
                .eq(TestEntities.Backpack::getCreatedAt, createdAt)
                .toSql(meta, mySql);

        assertEquals(Timestamp.from(createdAt), sql.params()[0]);
    }

    @Test
    public void testEq_RejectsNullValue() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> Condition.where(TestEntities.Backpack.class).eq(TestEntities.Backpack::getName, null));

        assertTrue(exception.getMessage().contains("isNull"));
    }

    @Test
    public void testIn_RejectsNullElement() {
        assertThrows(IllegalArgumentException.class,
                () -> Condition.where(TestEntities.Backpack.class)
                        .in(TestEntities.Backpack::getName, Arrays.asList("a", null)));
    }
}

