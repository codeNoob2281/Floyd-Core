package com.floyd.core.database.orm.meta;

import java.lang.reflect.Field;

/**
 * Field accessor backed by plain reflection.
 *
 * @author floyd
 */
final class ReflectionAccessor implements Accessor {

    private final Field field;

    ReflectionAccessor(Field field) {
        this.field = field;
    }

    @Override
    public Object get(Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read field " + field, e);
        }
    }

    @Override
    public void set(Object target, Object value) {
        try {
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot write field " + field, e);
        }
    }
}
