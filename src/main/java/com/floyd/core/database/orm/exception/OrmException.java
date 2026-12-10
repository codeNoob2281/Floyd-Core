package com.floyd.core.database.orm.exception;

/**
 * Base unchecked exception thrown by the ORM layer.
 *
 * @author floyd
 */
public class OrmException extends RuntimeException {

    public OrmException(String message) {
        super(message);
    }

    public OrmException(String message, Throwable cause) {
        super(message, cause);
    }
}
