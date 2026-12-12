package com.floyd.core.database.orm.query;

import java.io.Serializable;
import java.util.function.Function;

/**
 * A serializable property reference such as {@code PlayerData::getLevel}.
 * <p>
 * Being serializable is what allows the ORM to inspect the compiled method reference and
 * resolve the property name, which is then mapped to a column through the entity metadata.
 *
 * @param <T> the entity type
 * @param <R> the property type
 * @author floyd
 */
@FunctionalInterface
public interface SFunction<T, R> extends Function<T, R>, Serializable {
}
