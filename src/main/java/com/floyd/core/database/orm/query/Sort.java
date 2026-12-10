package com.floyd.core.database.orm.query;

import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.exception.EntityMappingException;
import com.floyd.core.database.orm.meta.EntityMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Ordering clause built from method references.
 * <pre>
 *     Sort.asc(PlayerBackpack.class, PlayerBackpack::getLevel)
 *             .thenDesc(PlayerBackpack::getId);
 * </pre>
 *
 * @param <T> the entity type, which fixes the property references accepted by this sort
 * @author floyd
 */
public final class Sort<T> {

    private final Class<T> entityType;
    private final List<Order> orders = new ArrayList<>();

    private Sort(Class<T> entityType) {
        this.entityType = entityType;
    }

    /**
     * Sorts ascending by the given properties.
     *
     * @param entityType the entity class
     * @param properties the properties
     * @param <T>        the entity type
     * @return a new sort
     */
    @SafeVarargs
    public static <T> Sort<T> asc(Class<T> entityType, SFunction<T, ?>... properties) {
        return new Sort<>(entityType).thenAsc(properties);
    }

    /**
     * Sorts descending by the given properties.
     *
     * @param entityType the entity class
     * @param properties the properties
     * @param <T>        the entity type
     * @return a new sort
     */
    @SafeVarargs
    public static <T> Sort<T> desc(Class<T> entityType, SFunction<T, ?>... properties) {
        return new Sort<>(entityType).thenDesc(properties);
    }

    /**
     * Appends ascending properties.
     *
     * @param properties the properties
     * @return this sort
     */
    @SafeVarargs
    public final Sort<T> thenAsc(SFunction<T, ?>... properties) {
        return append(properties, true);
    }

    /**
     * Appends descending properties.
     *
     * @param properties the properties
     * @return this sort
     */
    @SafeVarargs
    public final Sort<T> thenDesc(SFunction<T, ?>... properties) {
        return append(properties, false);
    }

    /**
     * Returns whether no ordering was configured.
     *
     * @return {@code true} when empty
     */
    public boolean isEmpty() {
        return orders.isEmpty();
    }

    /**
     * Renders the {@code ORDER BY} content, without the keyword.
     *
     * @param meta    the entity metadata used to resolve columns
     * @param dialect the active dialect
     * @return the rendered fragment, empty when nothing is sorted
     */
    public String render(EntityMeta<?> meta, SqlDialect dialect) {
        if (!entityType.isAssignableFrom(meta.type()) && !meta.type().isAssignableFrom(entityType)) {
            throw new EntityMappingException("Sort built for " + entityType.getName()
                    + " cannot be applied to entity " + meta.type().getName());
        }
        return orders.stream()
                .map(order -> dialect.quote(meta.requireColumn(order.reference().property()).columnName())
                        + (order.ascending() ? " ASC" : " DESC"))
                .reduce((left, right) -> left + ", " + right)
                .orElse("");
    }

    private Sort<T> append(SFunction<T, ?>[] properties, boolean ascending) {
        if (properties == null) {
            return this;
        }
        Arrays.stream(properties)
                .filter(Objects::nonNull)
                .map(LambdaMetadata::resolve)
                .map(reference -> new Order(reference, ascending))
                .forEach(orders::add);
        return this;
    }

    private record Order(LambdaMetadata.LambdaReference reference, boolean ascending) {
    }
}
