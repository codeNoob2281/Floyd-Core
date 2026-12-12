package com.floyd.core.database.orm.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares how an enum field is stored. Defaults to {@link EnumType#NAME}.
 *
 * @author floyd
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Enumerated {

    /**
     * The storage mode.
     *
     * @return the storage mode
     */
    EnumType value() default EnumType.NAME;
}
