package com.floyd.core.database;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enables database support for a Floyd plugin.
 * <p>
 * Put it on the plugin main class. {@code FloydPlugin} then registers
 * {@link FloydDatabaseConfiguration}, which creates the {@link DatabaseManager} from the
 * {@code database.*} configuration and lets the ORM auto-configuration wire the rest. Without the
 * annotation no connection pool is created and the ORM stays dormant, so a plugin that does not
 * use a database pays nothing.
 * <p>
 * The annotation is {@link Inherited}, so a plugin main class that extends an abstract base class
 * annotated with it is detected too. This matches the {@code @Enable*} annotations of Spring.
 * <p>
 * Example:
 * <pre>
 *     &#64;EnableDatabase
 *     public class MyPlugin extends FloydPlugin {
 *         ...
 *     }
 * </pre>
 *
 * @author floyd
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface EnableDatabase {
}
