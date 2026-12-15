package com.floyd.core.database.orm.type;

import com.floyd.core.database.orm.exception.OrmException;
import com.floyd.core.database.orm.type.handler.BigDecimalTypeHandler;
import com.floyd.core.database.orm.type.handler.BooleanTypeHandler;
import com.floyd.core.database.orm.type.handler.ByteArrayTypeHandler;
import com.floyd.core.database.orm.type.handler.DateTypeHandler;
import com.floyd.core.database.orm.type.handler.DoubleTypeHandler;
import com.floyd.core.database.orm.type.handler.FloatTypeHandler;
import com.floyd.core.database.orm.type.handler.InstantTypeHandler;
import com.floyd.core.database.orm.type.handler.IntegerTypeHandler;
import com.floyd.core.database.orm.type.handler.LocalDateTypeHandler;
import com.floyd.core.database.orm.type.handler.LocalDateTimeTypeHandler;
import com.floyd.core.database.orm.type.handler.LongTypeHandler;
import com.floyd.core.database.orm.type.handler.StringTypeHandler;
import com.floyd.core.database.orm.type.handler.UuidTypeHandler;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the {@link TypeHandler} used for a Java type.
 * <p>
 * Built-in handlers cover the common plugin types; call {@link #register} to add more
 * (for example a Bukkit {@code ItemStack} handler).
 *
 * @author floyd
 */
public class TypeHandlerRegistry {

    private final Map<Class<?>, TypeHandler<?>> handlers = new ConcurrentHashMap<>();

    public TypeHandlerRegistry() {
        registerDefaults();
    }

    private void registerDefaults() {
        register(String.class, new StringTypeHandler());
        register(Integer.class, new IntegerTypeHandler());
        register(Long.class, new LongTypeHandler());
        register(Double.class, new DoubleTypeHandler());
        register(Float.class, new FloatTypeHandler());
        register(Boolean.class, new BooleanTypeHandler());
        register(BigDecimal.class, new BigDecimalTypeHandler());
        register(UUID.class, new UuidTypeHandler());
        register(byte[].class, new ByteArrayTypeHandler());
        register(Instant.class, new InstantTypeHandler());
        register(LocalDateTime.class, new LocalDateTimeTypeHandler());
        register(LocalDate.class, new LocalDateTypeHandler());
        register(Date.class, new DateTypeHandler());
    }

    /**
     * Registers or replaces the handler of a type.
     *
     * @param type    the Java type
     * @param handler the handler
     * @param <T>     the Java type
     */
    public <T> void register(Class<T> type, TypeHandler<T> handler) {
        handlers.put(wrap(type), handler);
    }

    /**
     * Returns whether a handler exists for the type.
     *
     * @param type the Java type, primitives are accepted
     * @return {@code true} when a handler is registered
     */
    public boolean supports(Class<?> type) {
        return handlers.containsKey(wrap(type));
    }

    /**
     * Returns the handler of a type.
     *
     * @param type the Java type, primitives are accepted
     * @return the handler
     * @throws OrmException if no handler is registered
     */
    public TypeHandler<?> require(Class<?> type) {
        Class<?> key = wrap(type);
        TypeHandler<?> handler = handlers.get(key);
        if (handler == null) {
            throw new OrmException("No type handler registered for " + type.getName()
                    + ", register one with TypeHandlerRegistry#register");
        }
        return handler;
    }

    private static Class<?> wrap(Class<?> type) {
        if (type == null || !type.isPrimitive()) {
            return type;
        }
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == double.class) {
            return Double.class;
        }
        if (type == float.class) {
            return Float.class;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        if (type == short.class) {
            return Short.class;
        }
        if (type == byte.class) {
            return Byte.class;
        }
        if (type == char.class) {
            return Character.class;
        }
        return type;
    }
}
