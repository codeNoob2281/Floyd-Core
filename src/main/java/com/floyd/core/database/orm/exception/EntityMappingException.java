package com.floyd.core.database.orm.exception;

/**
 * Thrown when an entity class cannot be mapped to a table, for example a missing
 * {@code @Table}, a missing {@code @Id} or an unsupported field type.
 *
 * @author floyd
 */
public class EntityMappingException extends OrmException {

    public EntityMappingException(String message) {
        super(message);
    }

    public EntityMappingException(String message, Throwable cause) {
        super(message, cause);
    }
}
