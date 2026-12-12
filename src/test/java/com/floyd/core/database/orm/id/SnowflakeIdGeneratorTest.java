package com.floyd.core.database.orm.id;

import com.floyd.core.database.orm.exception.OrmException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class SnowflakeIdGeneratorTest {

    @Test
    public void testNextId_ProducesIncreasingValues() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1);

        long previous = generator.nextId();
        for (int i = 0; i < 1000; i++) {
            long current = generator.nextId();
            assertTrue(current > previous, "ids must increase, " + current + " <= " + previous);
            previous = current;
        }
    }

    @Test
    public void testNextId_IsUniqueUnderConcurrency() throws Exception {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(3, 2);
        int threads = 4;
        int perThread = 250;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<List<Long>>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> {
                    List<Long> ids = new ArrayList<>(perThread);
                    for (int j = 0; j < perThread; j++) {
                        ids.add(generator.nextId());
                    }
                    return ids;
                });
            }
            Set<Long> collected = new HashSet<>();
            for (Future<List<Long>> future : executor.invokeAll(tasks)) {
                collected.addAll(future.get());
            }
            assertEquals(threads * perThread, collected.size());
        } finally {
            executor.shutdown();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void testNextId_IsPositive() {
        assertTrue(new SnowflakeIdGenerator().nextId() > 0);
    }

    @Test
    public void testConstructor_RejectsOutOfRangeNodeIds() {
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(0, 32));
    }

    @Test
    public void testUuidGenerator_ProducesDistinctValues() {
        UuidIdGenerator generator = new UuidIdGenerator();

        Set<java.util.UUID> ids = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            ids.add(generator.nextId());
        }

        assertEquals(100, ids.size());
    }

    @Test
    public void testSnowflakeIds_OfDifferentNodesDoNotCollide() {
        SnowflakeIdGenerator first = new SnowflakeIdGenerator(1, 1);
        SnowflakeIdGenerator second = new SnowflakeIdGenerator(2, 1);

        assertTrue(first.nextId() != second.nextId());
    }

    @Test
    public void testNextId_KeepsIdsWithinLongRange() {
        long id = new SnowflakeIdGenerator(31, 31).nextId();

        assertTrue(id > 0 && id < Long.MAX_VALUE);
    }
}
