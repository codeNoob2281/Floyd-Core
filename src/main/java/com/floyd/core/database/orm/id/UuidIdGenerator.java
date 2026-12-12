package com.floyd.core.database.orm.id;

import java.util.UUID;

/**
 * Generates random {@link UUID} primary keys.
 *
 * @author floyd
 */
public class UuidIdGenerator implements IdGenerator<UUID> {

    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }
}
