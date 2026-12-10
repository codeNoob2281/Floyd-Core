package com.floyd.core.database.orm.annotation;

/**
 * Primary key generation strategy.
 *
 * @author floyd
 */
public enum IdStrategy {

    /**
     * The database generates the value (auto increment). The column type must be a
     * {@code Long} or {@code Integer}, and the value is read back after the insert.
     */
    AUTO,

    /**
     * The caller assigns the value before inserting. Nothing is generated.
     */
    INPUT,

    /**
     * A random {@link java.util.UUID} is assigned when the field is still {@code null}.
     */
    UUID,

    /**
     * A snowflake {@code Long} is assigned when the field is still {@code null}.
     */
    SNOWFLAKE
}
