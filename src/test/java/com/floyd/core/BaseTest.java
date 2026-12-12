package com.floyd.core;

import com.floyd.core.logging.ConsoleLogger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.function.Executable;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * @author floyd
 */
public abstract class BaseTest {

    @BeforeAll
    public static void beforeAll() {
        ConsoleLogger.initializeFirst(Logger.getGlobal(), null);
    }

    /**
     * Runs an action with the underlying {@link java.util.logging} logger muted.
     * <p>
     * Tests asserting failure paths would otherwise print the error log the production code
     * writes before throwing, which makes a green build look broken.
     *
     * @param action the action to run
     */
    protected static void silently(Executable action) {
        Logger logger = Logger.getGlobal();
        Level previous = logger.getLevel();
        logger.setLevel(Level.OFF);
        try {
            action.execute();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new AssertionError("Unexpected checked exception", e);
        } finally {
            logger.setLevel(previous);
        }
    }
}
