package com.floyd.core.database.orm.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the primary key field. Every entity requires exactly one.
 *
 * @author floyd
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Id {

    /**
     * How the primary key value is produced.
     *
     * @return the generation strategy
     */
    IdStrategy strategy() default IdStrategy.AUTO;
}
