package com.floyd.core.database.orm.meta;

import java.lang.invoke.VarHandle;

/**
 * Field accessor backed by a {@link VarHandle}.
 *
 * @author floyd
 */
final class VarHandleAccessor implements Accessor {

    private final VarHandle handle;

    VarHandleAccessor(VarHandle handle) {
        this.handle = handle;
    }

    @Override
    public Object get(Object target) {
        return handle.get(target);
    }

    @Override
    public void set(Object target, Object value) {
        handle.set(target, value);
    }
}
