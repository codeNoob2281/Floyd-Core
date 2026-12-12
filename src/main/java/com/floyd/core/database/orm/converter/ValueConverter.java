package com.floyd.core.database.orm.converter;

/**
 * Converts an attribute value into the value stored in a column and back.
 *
 * @param <A> the attribute (Java field) type
 * @param <B> the column type understood by the {@code TypeHandler} registry
 * @author floyd
 */
public interface ValueConverter<A, B> {

    /**
     * Converts the attribute value into its column representation.
     *
     * @param attribute the attribute value, never {@code null}
     * @return the value bound to the statement
     */
    B toDatabase(A attribute);

    /**
     * Converts the column value back into the attribute representation.
     *
     * @param column the value read from the result set, never {@code null}
     * @return the attribute value
     */
    A fromDatabase(B column);
}
