package com.floyd.core.database.orm.annotation;

/**
 * How an enum constant is stored.
 *
 * @author floyd
 */
public enum EnumType {

    /**
     * Stores {@link Enum#name()}.
     */
    NAME,

    /**
     * Stores {@link Enum#ordinal()}.
     */
    ORDINAL
}
