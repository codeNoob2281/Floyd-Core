package com.floyd.core.database.orm.meta;

/**
 * Derives a column name from a field name when {@code @Column} does not override it.
 *
 * @author floyd
 */
public interface NamingStrategy {

    /**
     * Converts a Java property name into a column name.
     *
     * @param property the property name
     * @return the column name
     */
    String toColumnName(String property);
}
