package com.floyd.core.database.orm.id;

import com.floyd.core.database.orm.exception.OrmException;

/**
 * Snowflake identifier generator: 41 bits of milliseconds since a fixed epoch, 5 bits of
 * datacenter, 5 bits of worker and 12 bits of sequence.
 * <p>
 * Two servers sharing a database must use different worker or datacenter ids, otherwise the
 * generated keys collide.
 *
 * @author floyd
 */
public class SnowflakeIdGenerator implements IdGenerator<Long> {

    /**
     * 2024-01-01T00:00:00Z, gives roughly 69 years of headroom.
     */
    private static final long EPOCH = 1704067200000L;

    private static final long WORKER_BITS = 5L;
    private static final long DATACENTER_BITS = 5L;
    private static final long SEQUENCE_BITS = 12L;

    private static final long MAX_WORKER_ID = ~(-1L << WORKER_BITS);
    private static final long MAX_DATACENTER_ID = ~(-1L << DATACENTER_BITS);
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);

    private final long workerId;
    private final long datacenterId;
    private long sequence;
    private long lastTimestamp = -1L;

    /**
     * Creates a generator for the default node (worker 1, datacenter 1).
     */
    public SnowflakeIdGenerator() {
        this(1L, 1L);
    }

    /**
     * Creates a generator for a node.
     *
     * @param workerId     worker id, 0 to 31
     * @param datacenterId datacenter id, 0 to 31
     */
    public SnowflakeIdGenerator(long workerId, long datacenterId) {
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("Worker id must be between 0 and " + MAX_WORKER_ID);
        }
        if (datacenterId < 0 || datacenterId > MAX_DATACENTER_ID) {
            throw new IllegalArgumentException("Datacenter id must be between 0 and " + MAX_DATACENTER_ID);
        }
        this.workerId = workerId;
        this.datacenterId = datacenterId;
    }

    @Override
    public synchronized Long nextId() {
        long timestamp = System.currentTimeMillis();
        if (timestamp < lastTimestamp) {
            long offset = lastTimestamp - timestamp;
            if (offset > 5L) {
                throw new OrmException("Clock moved backwards by " + offset + " ms, refusing to generate an id");
            }
            timestamp = waitUntil(lastTimestamp);
        }
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & SEQUENCE_MASK;
            if (sequence == 0) {
                timestamp = waitUntil(lastTimestamp + 1);
            }
        } else {
            sequence = 0L;
        }
        lastTimestamp = timestamp;
        return ((timestamp - EPOCH) << (WORKER_BITS + DATACENTER_BITS + SEQUENCE_BITS))
                | (datacenterId << (WORKER_BITS + SEQUENCE_BITS))
                | (workerId << SEQUENCE_BITS)
                | sequence;
    }

    private static long waitUntil(long target) {
        long timestamp = System.currentTimeMillis();
        while (timestamp < target) {
            Thread.onSpinWait();
            timestamp = System.currentTimeMillis();
        }
        return timestamp;
    }
}
