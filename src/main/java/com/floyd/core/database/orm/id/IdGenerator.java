package com.floyd.core.database.orm.id;

/**
 * Produces primary key values for {@code IdStrategy.UUID} and {@code IdStrategy.SNOWFLAKE}.
 *
 * @param <T> the id type
 * @author floyd
 */
public interface IdGenerator<T> {

    /**
     * Returns the next identifier.
     *
     * @return a new identifier
     */
    T nextId();
}
