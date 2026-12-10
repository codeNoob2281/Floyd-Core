package com.floyd.core.database.orm.type.handler;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * Normalizes the many shapes JDBC drivers return for date and time columns.
 *
 * @author floyd
 */
final class TemporalSupport {

    private TemporalSupport() {
    }

    static Instant toInstant(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Instant value) {
            return value;
        }
        if (raw instanceof Timestamp value) {
            return value.toInstant();
        }
        if (raw instanceof OffsetDateTime value) {
            return value.toInstant();
        }
        if (raw instanceof LocalDateTime value) {
            return value.toInstant(ZoneOffset.UTC);
        }
        if (raw instanceof java.sql.Date value) {
            return value.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC);
        }
        if (raw instanceof Number value) {
            return Instant.ofEpochMilli(value.longValue());
        }
        return parseInstant(raw.toString());
    }

    static LocalDateTime toLocalDateTime(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof LocalDateTime value) {
            return value;
        }
        if (raw instanceof Timestamp value) {
            return value.toLocalDateTime();
        }
        if (raw instanceof OffsetDateTime value) {
            return value.toLocalDateTime();
        }
        if (raw instanceof java.sql.Date value) {
            return value.toLocalDate().atStartOfDay();
        }
        if (raw instanceof Number value) {
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(value.longValue()), ZoneOffset.UTC);
        }
        return parseLocalDateTime(raw.toString());
    }

    static LocalDate toLocalDate(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof LocalDate value) {
            return value;
        }
        if (raw instanceof java.sql.Date value) {
            return value.toLocalDate();
        }
        if (raw instanceof Timestamp value) {
            return value.toLocalDateTime().toLocalDate();
        }
        if (raw instanceof Number value) {
            return Instant.ofEpochMilli(value.longValue()).atZone(ZoneOffset.UTC).toLocalDate();
        }
        return parseLocalDate(raw.toString());
    }

    private static Instant parseInstant(String text) {
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ignored) {
            // Fall through to the remaining formats
        }
        try {
            return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            // Fall through to the SQL timestamp format
        }
        return Timestamp.valueOf(text).toInstant();
    }

    private static LocalDateTime parseLocalDateTime(String text) {
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ignored) {
            // Fall through to the SQL timestamp format
        }
        return Timestamp.valueOf(text).toLocalDateTime();
    }

    private static LocalDate parseLocalDate(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ignored) {
            // Fall through to the SQL date format
        }
        return java.sql.Date.valueOf(text).toLocalDate();
    }
}
