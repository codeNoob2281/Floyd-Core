package com.floyd.core.database.orm;

/**
 * Optional tuning for the ORM auto-configuration.
 * <p>
 * Define a bean of this type in a plugin to change the snowflake node or the batch size; without
 * it {@link #defaults()} is used. The node ids belong to the deployment: every process sharing a
 * database must use a distinct worker or datacenter id, otherwise {@code IdStrategy.SNOWFLAKE}
 * keys collide.
 *
 * @param workerId     snowflake worker id, 0 to 31
 * @param datacenterId snowflake datacenter id, 0 to 31
 * @param batchSize    rows per batch chunk in {@code batchInsert}
 * @author floyd
 */
public record OrmOptions(long workerId, long datacenterId, int batchSize) {

    /**
     * Validates the values.
     *
     * @throws IllegalArgumentException when an id is out of range or the batch size is not positive
     */
    public OrmOptions {
        if (workerId < 0 || workerId > 31) {
            throw new IllegalArgumentException("Snowflake worker id must be between 0 and 31, got " + workerId);
        }
        if (datacenterId < 0 || datacenterId > 31) {
            throw new IllegalArgumentException("Snowflake datacenter id must be between 0 and 31, got " + datacenterId);
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("Batch size must be positive, got " + batchSize);
        }
    }

    /**
     * Returns the single node defaults used when a plugin does not define an {@code OrmOptions} bean.
     *
     * @return worker 1, datacenter 1, batch size 500
     */
    public static OrmOptions defaults() {
        return new OrmOptions(1L, 1L, 500);
    }
}
