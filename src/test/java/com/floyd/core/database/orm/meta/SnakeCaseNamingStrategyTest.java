package com.floyd.core.database.orm.meta;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * @author floyd
 */
public class SnakeCaseNamingStrategyTest {

    private final NamingStrategy strategy = new SnakeCaseNamingStrategy();

    @Test
    public void testToColumnName_KeepsSingleWord() {
        assertEquals("level", strategy.toColumnName("level"));
    }

    @Test
    public void testToColumnName_SplitsCamelCase() {
        assertEquals("player_uuid", strategy.toColumnName("playerUuid"));
        assertEquals("updated_at", strategy.toColumnName("updatedAt"));
        assertEquals("home_world_name", strategy.toColumnName("homeWorldName"));
    }

    @Test
    public void testToColumnName_SplitsAcronyms() {
        assertEquals("url_value", strategy.toColumnName("URLValue"));
    }

    @Test
    public void testToColumnName_KeepsExistingUnderscore() {
        assertEquals("already_snake", strategy.toColumnName("already_snake"));
    }

    @Test
    public void testToColumnName_RejectsBlankProperty() {
        assertThrows(IllegalArgumentException.class, () -> strategy.toColumnName(""));
        assertThrows(IllegalArgumentException.class, () -> strategy.toColumnName(null));
    }
}
