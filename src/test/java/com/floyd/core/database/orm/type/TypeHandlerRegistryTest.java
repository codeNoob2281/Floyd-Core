package com.floyd.core.database.orm.type;

import com.floyd.core.database.orm.exception.OrmException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class TypeHandlerRegistryTest {

    private final TypeHandlerRegistry registry = new TypeHandlerRegistry();

    @Test
    public void testSupports_CommonTypes() {
        assertTrue(registry.supports(String.class));
        assertTrue(registry.supports(Integer.class));
        assertTrue(registry.supports(Long.class));
        assertTrue(registry.supports(Double.class));
        assertTrue(registry.supports(Float.class));
        assertTrue(registry.supports(Boolean.class));
        assertTrue(registry.supports(BigDecimal.class));
        assertTrue(registry.supports(UUID.class));
        assertTrue(registry.supports(byte[].class));
        assertTrue(registry.supports(Instant.class));
        assertTrue(registry.supports(LocalDateTime.class));
        assertTrue(registry.supports(LocalDate.class));
        assertTrue(registry.supports(java.util.Date.class));
    }

    @Test
    public void testSupports_ResolvesPrimitivesToWrappers() {
        assertTrue(registry.supports(int.class));
        assertTrue(registry.supports(long.class));
        assertTrue(registry.supports(double.class));
        assertTrue(registry.supports(boolean.class));
        assertSame(registry.require(Integer.class), registry.require(int.class));
    }

    @Test
    public void testSupports_ReturnsFalseForUnknownType() {
        assertFalse(registry.supports(java.util.List.class));
    }

    @Test
    public void testRequire_ThrowsHelpfulMessageForUnknownType() {
        OrmException exception = assertThrows(OrmException.class, () -> registry.require(java.util.List.class));
        assertTrue(exception.getMessage().contains("java.util.List"));
        assertTrue(exception.getMessage().contains("register"));
    }

    @Test
    public void testRegister_OverridesExistingHandler() {
        TypeHandler<String> custom = new TypeHandler<>() {
            @Override
            public String read(java.sql.ResultSet resultSet, int index) {
                return "custom";
            }

            @Override
            public void write(java.sql.PreparedStatement statement, int index, String value,
                              com.floyd.core.database.orm.dialect.SqlDialect dialect) {
                // no-op
            }

            @Override
            public int sqlType() {
                return java.sql.Types.VARCHAR;
            }
        };

        registry.register(String.class, custom);

        assertSame(custom, registry.require(String.class));
        assertInstanceOf(TypeHandler.class, registry.require(String.class));
    }
}
