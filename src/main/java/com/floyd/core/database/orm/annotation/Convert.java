package com.floyd.core.database.orm.annotation;

import com.floyd.core.database.orm.converter.ValueConverter;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Converts a field into a database friendly value before it is bound, and back when it is read.
 * <p>
 * The converter is the extension point for types the ORM does not know about, for example a
 * {@code List<ItemStack>} stored as JSON.
 *
 * @author floyd
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Convert {

    /**
     * Converter implementation. It must expose a public no-arg constructor.
     *
     * @return the converter class
     */
    Class<? extends ValueConverter<?, ?>> value();
}
