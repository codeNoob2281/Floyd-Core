package com.floyd.core.database.orm.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class as a persistable entity and declares its table.
 * <p>
 * Example:
 * <pre>
 *     &#64;Table("player_backpack")
 *     public class PlayerBackpack {
 *         &#64;Id
 *         private Long id;
 *     }
 * </pre>
 *
 * @author floyd
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Table {

    /**
     * Table name. A schema qualified name such as {@code game.player_backpack} is allowed,
     * each part is quoted separately.
     *
     * @return the table name
     */
    String value();
}
