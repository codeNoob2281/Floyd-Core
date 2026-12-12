package com.floyd.core.database.orm.meta;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;

/**
 * Reads and writes an entity field. Uses a {@link VarHandle} when the field is reachable
 * and falls back to plain reflection otherwise.
 *
 * @author floyd
 */
interface Accessor {

    Object get(Object target);

    void set(Object target, Object value);

    static Accessor of(Field field) {
        try {
            VarHandle handle = MethodHandles.privateLookupIn(field.getDeclaringClass(), MethodHandles.lookup())
                    .findVarHandle(field.getDeclaringClass(), field.getName(), field.getType());
            return new VarHandleAccessor(handle);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall back to reflection, for example when the entity lives in a closed module
        }
        field.setAccessible(true);
        return new ReflectionAccessor(field);
    }
}
