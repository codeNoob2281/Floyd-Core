package com.floyd.core.util;

import com.floyd.core.common.util.LogMessageFormatter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author floyd
 */
public class LogMessageFormatterTest {

    @Test
    public void testFormat_ReplacesEachPlaceholderInOrder() {
        LogMessageFormatter.FormattedMessage result = LogMessageFormatter.format("{} is {} years old", "Alice", 25);

        assertEquals("Alice is 25 years old", result.message());
        assertNull(result.throwable());
    }

    @Test
    public void testFormat_WithoutArgumentsReturnsPattern() {
        assertEquals("Hello, World!", LogMessageFormatter.format("Hello, World!").message());
    }

    @Test
    public void testFormat_WithNullPatternReturnsNullMessage() {
        assertNull(LogMessageFormatter.format(null, "arg").message());
    }

    @Test
    public void testFormat_WithNullArgumentPrintsNull() {
        assertEquals("Value: null", LogMessageFormatter.format("Value: {}", (Object) null).message());
    }

    @Test
    public void testFormat_KeepsExtraPlaceholdersWhenArgumentsRunOut() {
        assertEquals("a {} b", LogMessageFormatter.format("a {} b").message());
        assertEquals("a 1 b {}", LogMessageFormatter.format("a {} b {}", 1).message());
    }

    @Test
    public void testFormat_IgnoresExtraArguments() {
        assertEquals("only 1", LogMessageFormatter.format("only {}", 1, 2, 3).message());
    }

    @Test
    public void testFormat_EscapedPlaceholderIsLiteral() {
        LogMessageFormatter.FormattedMessage result = LogMessageFormatter.format("Hi \\{}. My name is {}.", "Alice");

        assertEquals("Hi {}. My name is Alice.", result.message());
    }

    @Test
    public void testFormat_DeepPrintsArrays() {
        assertEquals("[1, 2, 3]", LogMessageFormatter.format("{}", new int[]{1, 2, 3}).message());
        assertEquals("[[a, b], []]",
                LogMessageFormatter.format("{}", (Object) new Object[]{new Object[]{"a", "b"}, new Object[0]})
                        .message());
        assertEquals("[a, null]", LogMessageFormatter.format("{}", (Object) new Object[]{"a", null}).message());
    }

    @Test
    public void testFormat_ExtractsTrailingThrowable() {
        RuntimeException failure = new RuntimeException("boom");

        LogMessageFormatter.FormattedMessage result = LogMessageFormatter.format("failed: {}", "task", failure);

        assertEquals("failed: task", result.message());
        assertSame(failure, result.throwable());
    }

    @Test
    public void testFormat_ExtractsThrowableEvenWithoutPlaceholder() {
        IllegalStateException failure = new IllegalStateException("bad state");

        LogMessageFormatter.FormattedMessage result = LogMessageFormatter.format("Error", failure);

        assertEquals("Error", result.message());
        assertSame(failure, result.throwable());
    }

    @Test
    public void testFormat_KeepsThrowableAsArgumentWhenNotTrailing() {
        RuntimeException failure = new RuntimeException("boom");

        LogMessageFormatter.FormattedMessage result = LogMessageFormatter.format("{} then {}", failure, "tail");

        assertEquals(failure.toString() + " then tail", result.message());
        assertNull(result.throwable());
    }

    @Test
    public void testFormat_HandlesTextAroundAndBetweenPlaceholders() {
        assertEquals("a-1-b-2-c", LogMessageFormatter.format("a-{}-b-{}-c", 1, 2).message());
        assertEquals("{}", LogMessageFormatter.format("{}", "{}").message());
    }

    @Test
    public void testFormat_DoubleBackslashKeepsThePlaceholder() {
        assertEquals("a\\\\x", LogMessageFormatter.format("a\\\\{}", "x").message());
    }

    @Test
    public void testFormat_KeepsLoneBackslash() {
        assertEquals("path\\file {}", LogMessageFormatter.format("path\\file {}").message());
    }

    @Test
    public void testFormattedMessage_IsImmutableCarrier() {
        LogMessageFormatter.FormattedMessage result = LogMessageFormatter.format("ok");
        assertNotNull(result.toString());
        assertTrue(result.toString().contains("ok"));
    }
}
