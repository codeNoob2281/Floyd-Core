package com.floyd.core.database.orm.query;

import com.floyd.core.database.orm.dialect.MySqlDialect;
import com.floyd.core.database.orm.dialect.PostgreSqlDialect;
import com.floyd.core.database.orm.exception.EntityMappingException;
import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class SortTest {

    private final EntityMetaRegistry registry = new EntityMetaRegistry();
    private final EntityMeta<TestEntities.Backpack> meta = registry.require(TestEntities.Backpack.class);
    private final MySqlDialect mySql = new MySqlDialect();

    @Test
    public void testAsc_RendersSingleColumn() {
        assertEquals("`level` ASC", Sort.asc(TestEntities.Backpack.class, TestEntities.Backpack::getLevel).render(meta, mySql));
    }

    @Test
    public void testDesc_RendersSingleColumn() {
        assertEquals("`level` DESC", Sort.desc(TestEntities.Backpack.class, TestEntities.Backpack::getLevel).render(meta, mySql));
    }

    @Test
    public void testThenDesc_AppendsOrderedColumns() {
        String rendered = Sort.asc(TestEntities.Backpack.class, TestEntities.Backpack::getLevel)
                .thenDesc(TestEntities.Backpack::getId)
                .render(meta, mySql);

        assertEquals("`level` ASC, `id` DESC", rendered);
    }

    @Test
    public void testRender_UsesDialectQuoting() {
        assertEquals("\"level\" ASC", Sort.asc(TestEntities.Backpack.class, TestEntities.Backpack::getLevel)
                .render(meta, new PostgreSqlDialect()));
    }

    @Test
    public void testIsEmpty_ForSortWithoutColumn() {
        assertTrue(Sort.asc(TestEntities.Backpack.class).isEmpty());
        assertFalse(Sort.asc(TestEntities.Backpack.class, TestEntities.Backpack::getLevel).isEmpty());
        assertEquals("", Sort.asc(TestEntities.Backpack.class).render(meta, mySql));
    }

    @Test
    public void testRender_ThrowsForUnknownProperty() {
        assertThrows(EntityMappingException.class,
                () -> Sort.asc(TestEntities.Token.class, TestEntities.Token::getValue).render(meta, mySql));
    }
}
