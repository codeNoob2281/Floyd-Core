package com.floyd.core.common.util;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Formats log messages with {@code {}} placeholders, replacing the {@code MessageFormatter} that
 * used to be pulled from slf4j.
 * <p>
 * The behaviour follows the subset slf4j provides, which the logger and {@code StrUtil} relied on:
 * <ul>
 *   <li>{@code {}} is replaced in order by the next argument;</li>
 *   <li>{@code \{} } is an escaped literal {@code {}};</li>
 *   <li>arrays are deep printed instead of using their identity hash code;</li>
 *   <li>a trailing {@link Throwable} argument is treated as the error, not as a placeholder value;</li>
 *   <li>leftover placeholders stay untouched when the arguments run out.</li>
 * </ul>
 * One detail deliberately differs from slf4j: escaping is decided by the parity of the
 * backslashes in front of the placeholder, while slf4j only looks at the previous character.
 * {@code \\{}} (two backslashes) therefore stays a placeholder here and keeps both backslashes,
 * where slf4j would treat it as escaped and drop one. The parity rule is the only sane one, and
 * {@link StrUtil#format(String, Object...)} exposes it to downstream plugins.
 *
 * @author floyd
 */
public final class LogMessageFormatter {

    private static final char ESCAPE_CHAR = '\\';
    private static final String DELIMITER = "{}";

    private LogMessageFormatter() {
    }

    /**
     * Formats a message.
     *
     * @param pattern the message template, may be {@code null}
     * @param args    the arguments, a trailing {@link Throwable} is treated as the error
     * @return the formatted message and the extracted throwable, never {@code null}
     */
    public static FormattedMessage format(String pattern, Object... args) {
        Throwable throwable = lastThrowable(args);
        Object[] values = throwable == null ? args : trimLast(args);
        return new FormattedMessage(render(pattern, values), throwable);
    }

    private static Throwable lastThrowable(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        Object last = args[args.length - 1];
        return last instanceof Throwable error ? error : null;
    }

    private static Object[] trimLast(Object[] args) {
        return Arrays.copyOf(args, args.length - 1);
    }

    private static String render(String pattern, Object[] args) {
        if (pattern == null) {
            return null;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        StringBuilder result = new StringBuilder(pattern.length() + 50);
        int cursor = 0;
        for (int index = 0; index < args.length; index++) {
            int placeholder = pattern.indexOf(DELIMITER, cursor);
            if (placeholder == -1) {
                if (cursor == 0) {
                    return pattern;
                }
                result.append(pattern, cursor, pattern.length());
                return result.toString();
            }
            if (isEscaped(pattern, placeholder)) {
                index--;
                result.append(pattern, cursor, placeholder - 1).append('{');
                cursor = placeholder + 1;
                continue;
            }
            result.append(pattern, cursor, placeholder);
            appendValue(result, args[index], new IdentityHashMap<>());
            cursor = placeholder + DELIMITER.length();
        }
        result.append(pattern, cursor, pattern.length());
        return result.toString();
    }

    /**
     * A placeholder is escaped when the character before it is a single backslash.
     */
    private static boolean isEscaped(String pattern, int placeholderIndex) {
        if (placeholderIndex == 0) {
            return false;
        }
        int backslashes = 0;
        for (int i = placeholderIndex - 1; i >= 0 && pattern.charAt(i) == ESCAPE_CHAR; i--) {
            backslashes++;
        }
        return backslashes % 2 == 1;
    }

    private static void appendValue(StringBuilder target, Object value, Map<Object, Object> visiting) {
        if (value == null) {
            target.append("null");
            return;
        }
        if (!value.getClass().isArray()) {
            target.append(value);
            return;
        }
        if (visiting.containsKey(value)) {
            target.append("[...]");
            return;
        }
        visiting.put(value, value);
        if (value instanceof Object[] objects) {
            target.append('[');
            for (int i = 0; i < objects.length; i++) {
                if (i > 0) {
                    target.append(", ");
                }
                appendValue(target, objects[i], visiting);
            }
            target.append(']');
            return;
        }
        target.append(primitiveArrayToString(value));
    }

    private static String primitiveArrayToString(Object array) {
        if (array instanceof int[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof long[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof short[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof byte[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof char[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof boolean[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof float[] values) {
            return Arrays.toString(values);
        }
        if (array instanceof double[] values) {
            return Arrays.toString(values);
        }
        return String.valueOf(array);
    }

    /**
     * Result of formatting: the message plus the throwable extracted from the arguments.
     *
     * @param message   the formatted message, {@code null} when the pattern was {@code null}
     * @param throwable the trailing throwable, {@code null} when there was none
     */
    public record FormattedMessage(String message, Throwable throwable) {

        @Override
        public String toString() {
            return throwable == null ? message : message + " | " + throwable;
        }
    }
}
