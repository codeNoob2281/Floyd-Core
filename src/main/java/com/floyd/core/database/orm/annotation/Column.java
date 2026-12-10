package com.floyd.core.database.orm.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Customizes the column mapped to a field.
 * <p>
 * A field without this annotation is mapped by the configured naming strategy, so the
 * annotation is only needed when the column name differs from the convention.
 *
 * @author floyd
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Column {

    /**
     * Column name. Empty means "derive it from the field name".
     *
     * @return the column name
     */
    String value() default "";

    /**
     * Excludes the field from persistence, useful for derived state.
     *
     * @return {@code true} to skip the field
     */
    boolean ignore() default false;

    /**
     * Whether the column participates in {@code INSERT}. Generated primary keys are
     * excluded automatically.
     *
     * @return {@code false} to never insert the column
     */
    boolean insertable() default true;

    /**
     * Whether the column participates in {@code UPDATE ... SET}.
     *
     * @return {@code false} to never update the column
     */
    boolean updatable() default true;
}
