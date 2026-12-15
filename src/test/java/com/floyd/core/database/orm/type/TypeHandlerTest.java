package com.floyd.core.database.orm.type;

import com.floyd.core.database.orm.annotation.EnumType;
import com.floyd.core.database.orm.converter.ValueConverter;
import com.floyd.core.database.orm.dialect.MySqlDialect;
import com.floyd.core.database.orm.dialect.PostgreSqlDialect;
import com.floyd.core.database.orm.type.handler.BooleanTypeHandler;
import com.floyd.core.database.orm.type.handler.ConvertedTypeHandler;
import com.floyd.core.database.orm.type.handler.DateTypeHandler;
import com.floyd.core.database.orm.type.handler.EnumTypeHandler;
import com.floyd.core.database.orm.type.handler.InstantTypeHandler;
import com.floyd.core.database.orm.type.handler.IntegerTypeHandler;
import com.floyd.core.database.orm.type.handler.LocalDateTypeHandler;
import com.floyd.core.database.orm.type.handler.StringTypeHandler;
import com.floyd.core.database.orm.type.handler.UuidTypeHandler;
import org.junit.jupiter.api.Test;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * @author floyd
 */
public class TypeHandlerTest {

    private final ResultSet resultSet = mock(ResultSet.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final MySqlDialect mySql = new MySqlDialect();
    private final PostgreSqlDialect postgreSql = new PostgreSqlDialect();

    @Test
    public void testIntegerRead_PreservesSqlNull() throws Exception {
        when(resultSet.getObject(1)).thenReturn(null);

        assertNull(new IntegerTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testIntegerRead_ConvertsNumber() throws Exception {
        when(resultSet.getObject(1)).thenReturn(7L);

        assertEquals(7, new IntegerTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testIntegerWrite_BindsNullWithJdbcType() throws Exception {
        new IntegerTypeHandler().write(statement, 1, null, mySql);

        verify(statement).setNull(1, Types.INTEGER);
    }

    @Test
    public void testStringWrite_BindsValue() throws Exception {
        new StringTypeHandler().write(statement, 1, "floyd", mySql);

        verify(statement).setString(1, "floyd");
    }

    @Test
    public void testBooleanRead_AcceptsTinyIntAndBoolean() throws Exception {
        BooleanTypeHandler handler = new BooleanTypeHandler();

        when(resultSet.getObject(1)).thenReturn(1);
        assertEquals(true, handler.read(resultSet, 1));

        when(resultSet.getObject(2)).thenReturn(0);
        assertEquals(false, handler.read(resultSet, 2));

        when(resultSet.getObject(3)).thenReturn(Boolean.TRUE);
        assertEquals(true, handler.read(resultSet, 3));
    }

    @Test
    public void testBooleanWrite_UsesDialectSpecificValue() throws Exception {
        BooleanTypeHandler handler = new BooleanTypeHandler();

        handler.write(statement, 1, true, mySql);
        verify(statement).setObject(1, 1);

        handler.write(statement, 2, true, postgreSql);
        verify(statement).setObject(2, true);
    }

    @Test
    public void testUuidRead_ParsesCanonicalString() throws Exception {
        UUID id = UUID.randomUUID();
        when(resultSet.getObject(1)).thenReturn(id.toString());

        assertEquals(id, new UuidTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testUuidRead_ParsesBinaryColumn() throws Exception {
        UUID id = UUID.randomUUID();
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(16);
        buffer.putLong(id.getMostSignificantBits());
        buffer.putLong(id.getLeastSignificantBits());
        when(resultSet.getObject(1)).thenReturn(buffer.array());

        assertEquals(id, new UuidTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testUuidWrite_BindsCanonicalString() throws Exception {
        UUID id = UUID.randomUUID();

        new UuidTypeHandler().write(statement, 1, id, mySql);

        verify(statement).setString(1, id.toString());
    }

    @Test
    public void testEnumRead_ByNameAndOrdinal() throws Exception {
        when(resultSet.getObject(1)).thenReturn("ON");
        assertEquals(Switch.ON, new EnumTypeHandler<>(Switch.class, EnumType.NAME).read(resultSet, 1));

        when(resultSet.getObject(2)).thenReturn(1);
        assertEquals(Switch.OFF, new EnumTypeHandler<>(Switch.class, EnumType.ORDINAL).read(resultSet, 2));
    }

    @Test
    public void testEnumRead_RejectsOutOfRangeOrdinal() {
        assertThrows(Exception.class, () -> {
            when(resultSet.getObject(1)).thenReturn(9);
            new EnumTypeHandler<>(Switch.class, EnumType.ORDINAL).read(resultSet, 1);
        });
    }

    @Test
    public void testEnumWrite_UsesOrdinalWhenConfigured() throws Exception {
        new EnumTypeHandler<>(Switch.class, EnumType.ORDINAL).write(statement, 1, Switch.OFF, mySql);

        verify(statement).setInt(1, 1);
    }

    @Test
    public void testInstantRead_FromTimestamp() throws Exception {
        Instant instant = Instant.parse("2026-01-02T03:04:05Z");
        when(resultSet.getObject(1)).thenReturn(Timestamp.from(instant));

        assertEquals(instant, new InstantTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testLocalDateRead_FromSqlDate() throws Exception {
        when(resultSet.getObject(1)).thenReturn(java.sql.Date.valueOf("2026-01-02"));

        assertEquals(LocalDate.of(2026, 1, 2), new LocalDateTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testDateRead_FromTimestamp() throws Exception {
        Instant instant = Instant.parse("2026-01-02T03:04:05.678Z");
        when(resultSet.getObject(1)).thenReturn(Timestamp.from(instant));

        assertEquals(Date.from(instant), new DateTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testDateRead_PreservesSqlNull() throws Exception {
        when(resultSet.getObject(1)).thenReturn(null);

        assertNull(new DateTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testDateRead_FromSqlDate() throws Exception {
        when(resultSet.getObject(1)).thenReturn(java.sql.Date.valueOf("2026-01-02"));

        assertEquals(Date.from(LocalDate.of(2026, 1, 2).atStartOfDay().toInstant(ZoneOffset.UTC)),
                new DateTypeHandler().read(resultSet, 1));
    }

    @Test
    public void testDateWrite_BindsTimestamp() throws Exception {
        Date date = Date.from(Instant.parse("2026-01-02T03:04:05.678Z"));

        new DateTypeHandler().write(statement, 1, date, mySql);

        verify(statement).setTimestamp(1, new Timestamp(date.getTime()));
    }

    @Test
    public void testDateWrite_BindsNullWithTimestampType() throws Exception {
        new DateTypeHandler().write(statement, 1, null, mySql);

        verify(statement).setNull(1, Types.TIMESTAMP);
    }

    @Test
    public void testDateToParameter_ConvertsToTimestamp() {
        Date date = Date.from(Instant.parse("2026-01-02T03:04:05.678Z"));

        assertEquals(new Timestamp(date.getTime()), new DateTypeHandler().toParameter(date, mySql));
        assertNull(new DateTypeHandler().toParameter(null, mySql));
    }

    @Test
    public void testConvertedHandler_ConvertsBothDirections() throws Exception {
        ConvertedTypeHandler<String, String> handler =
                new ConvertedTypeHandler<>(new UppercaseConverter(), new StringTypeHandler());

        when(resultSet.getObject(1)).thenReturn("floyd");
        assertEquals("floyd", handler.read(resultSet, 1));

        handler.write(statement, 1, "floyd", mySql);
        verify(statement).setString(1, "FLOYD");
    }

    @Test
    public void testConvertedHandler_BindsNullWhenValueIsNull() throws Exception {
        ConvertedTypeHandler<String, String> handler =
                new ConvertedTypeHandler<>(new UppercaseConverter(), new StringTypeHandler());

        handler.write(statement, 1, null, mySql);

        verify(statement).setNull(1, Types.VARCHAR);
    }

    @Test
    public void testToParameter_ConvertsUuidToCanonicalString() {
        UUID id = UUID.randomUUID();

        assertEquals(id.toString(), new UuidTypeHandler().toParameter(id, mySql));
    }

    @Test
    public void testToParameter_ConvertsInstantToTimestamp() {
        Instant instant = Instant.parse("2026-12-10T08:00:00Z");

        assertEquals(Timestamp.from(instant), new InstantTypeHandler().toParameter(instant, mySql));
    }

    @Test
    public void testToParameter_ConvertsEnumByNameAndOrdinal() {
        assertEquals("OFF", new EnumTypeHandler<>(Switch.class, EnumType.NAME).toParameter(Switch.OFF, mySql));
        assertEquals(1, new EnumTypeHandler<>(Switch.class, EnumType.ORDINAL).toParameter(Switch.OFF, mySql));
    }

    @Test
    public void testToParameter_ConvertsBooleanThroughTheDialect() {
        assertEquals(1, new BooleanTypeHandler().toParameter(true, mySql));
        assertEquals(true, new BooleanTypeHandler().toParameter(true, postgreSql));
    }

    @Test
    public void testToParameter_ConvertsThroughTheConverterThenDelegates() {
        ConvertedTypeHandler<String, String> handler =
                new ConvertedTypeHandler<>(new UppercaseConverter(), new StringTypeHandler());

        assertEquals("FLOYD", handler.toParameter("floyd", mySql));
        assertNull(handler.toParameter(null, mySql));
    }

    private enum Switch {
        ON, OFF
    }

    /**
     * Stores lowercase text, reads uppercase text back.
     */
    public static class UppercaseConverter implements ValueConverter<String, String> {

        @Override
        public String toDatabase(String attribute) {
            return attribute.toUpperCase();
        }

        @Override
        public String fromDatabase(String column) {
            return column.toLowerCase();
        }
    }
}
