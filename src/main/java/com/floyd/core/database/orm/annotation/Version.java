package com.floyd.core.database.orm.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the optimistic locking column of an entity.
 * <p>
 * The field must be a {@code long}, {@code Long}, {@code int} or {@code Integer}. Every
 * {@code UPDATE} of such an entity adds {@code AND <version> = ?} to its {@code WHERE} clause and
 * writes {@code <version> = <version> + 1}, so two writers racing on the same row cannot both
 * commit: the loser gets an affected row count of {@code 0}.
 * <p>
 * Example:
 * <pre>
 *     &#64;Table("player_backpack")
 *     public class PlayerBackpack {
 *         &#64;Id(strategy = IdStrategy.INPUT)
 *         private String playerUuid;
 *         &#64;Version
 *         private long version;
 *     }
 * </pre>
 * The starting value is chosen by the caller, not by the ORM: write {@code 1} when inserting a
 * new row, then let {@code updateById} / {@code updateSelective} bump it on every successful
 * update. {@code upsert} is rejected for a versioned entity because overwriting a row by primary
 * key ignores the optimistic lock.
 *
 * @author floyd
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Version {
}
