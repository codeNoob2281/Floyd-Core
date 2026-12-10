package com.floyd.core.database.orm.query;

import com.floyd.core.database.orm.dialect.SqlAndParams;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.exception.EntityMappingException;
import com.floyd.core.database.orm.meta.EntityMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Mutable condition builder producing a {@code WHERE} fragment.
 * <p>
 * Columns are referenced with method references, so a typo fails before the statement runs:
 * <pre>
 *     Condition.where(PlayerBackpack.class)
 *             .eq(PlayerBackpack::getOwner, uuid)
 *             .ge(PlayerBackpack::getLevel, 5)
 *             .or(Condition.where(PlayerBackpack.class).isNull(PlayerBackpack::getNickname));
 * </pre>
 * Values are always bound as {@code ?} parameters. {@link #raw(String, Object...)} is the
 * escape hatch for expressions the builder cannot express and must never receive user input.
 * <p>
 * Instances are mutable and not thread safe: create one condition per query.
 *
 * @param <T> the entity type, which fixes the property references accepted by this condition
 * @author floyd
 */
public final class Condition<T> {

    private final Class<T> entityType;
    private final List<Criterion> criteria = new ArrayList<>();
    private boolean nextIsOr;

    private Condition(Class<T> entityType) {
        this.entityType = entityType;
    }

    /**
     * Creates an empty condition for an entity type.
     *
     * @param entityType the entity class
     * @param <T>        the entity type
     * @return a new condition
     */
    public static <T> Condition<T> where(Class<T> entityType) {
        if (entityType == null) {
            throw new IllegalArgumentException("Entity type must not be null");
        }
        return new Condition<>(entityType);
    }

    /**
     * Returns the entity type this condition is written for.
     *
     * @return the entity type
     */
    public Class<T> entityType() {
        return entityType;
    }

    /**
     * Returns whether the condition carries no criterion.
     *
     * @return {@code true} when empty
     */
    public boolean isEmpty() {
        return criteria.isEmpty();
    }

    /**
     * Joins the next criterion with {@code OR} instead of {@code AND}.
     *
     * @return this condition
     */
    public Condition<T> or() {
        nextIsOr = true;
        return this;
    }

    public Condition<T> eq(SFunction<T, ?> property, Object value) {
        return add(comparison(property, "=", value));
    }

    public Condition<T> ne(SFunction<T, ?> property, Object value) {
        return add(comparison(property, "<>", value));
    }

    public Condition<T> gt(SFunction<T, ?> property, Object value) {
        return add(comparison(property, ">", value));
    }

    public Condition<T> ge(SFunction<T, ?> property, Object value) {
        return add(comparison(property, ">=", value));
    }

    public Condition<T> lt(SFunction<T, ?> property, Object value) {
        return add(comparison(property, "<", value));
    }

    public Condition<T> le(SFunction<T, ?> property, Object value) {
        return add(comparison(property, "<=", value));
    }

    /**
     * Compares with {@code LIKE}. The caller is responsible for the {@code %} wildcards.
     *
     * @param property the property
     * @param pattern  the pattern
     * @return this condition
     */
    public Condition<T> like(SFunction<T, ?> property, String pattern) {
        return add(comparison(property, "LIKE", pattern));
    }

    public Condition<T> isNull(SFunction<T, ?> property) {
        return add(new NullCheck(LambdaMetadata.resolve(property), true));
    }

    public Condition<T> isNotNull(SFunction<T, ?> property) {
        return add(new NullCheck(LambdaMetadata.resolve(property), false));
    }

    public Condition<T> between(SFunction<T, ?> property, Object low, Object high) {
        return add(new Between(LambdaMetadata.resolve(property), low, high));
    }

    public Condition<T> in(SFunction<T, ?> property, Collection<?> values) {
        return add(new InList(LambdaMetadata.resolve(property),
                values == null ? List.of() : new ArrayList<>(values), false));
    }

    public Condition<T> in(SFunction<T, ?> property, Object... values) {
        return in(property, values == null ? List.of() : Arrays.asList(values));
    }

    public Condition<T> notIn(SFunction<T, ?> property, Collection<?> values) {
        return add(new InList(LambdaMetadata.resolve(property),
                values == null ? List.of() : new ArrayList<>(values), true));
    }

    public Condition<T> notIn(SFunction<T, ?> property, Object... values) {
        return notIn(property, values == null ? List.of() : Arrays.asList(values));
    }

    /**
     * Adds a nested condition joined with {@code AND}, wrapped in parentheses.
     *
     * @param other the nested condition
     * @return this condition
     */
    public Condition<T> and(Condition<T> other) {
        if (other == null || other.isEmpty()) {
            return this;
        }
        return add(new Group(other));
    }

    /**
     * Adds a nested condition joined with {@code OR}, wrapped in parentheses.
     *
     * @param other the nested condition
     * @return this condition
     */
    public Condition<T> or(Condition<T> other) {
        if (other == null || other.isEmpty()) {
            return this;
        }
        nextIsOr = true;
        return add(new Group(other));
    }

    /**
     * Adds a raw SQL fragment joined with {@code AND}.
     *
     * @param sql    the fragment
     * @param params the bound parameters
     * @return this condition
     */
    public Condition<T> raw(String sql, Object... params) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("Raw condition must not be blank");
        }
        return add(new RawSql(sql, params == null ? new Object[0] : params.clone()));
    }

    /**
     * Renders the condition without the {@code WHERE} keyword.
     *
     * @param meta    the entity metadata used to resolve columns
     * @param dialect the active dialect
     * @return the SQL fragment and its parameters, empty when the condition is empty
     */
    public SqlAndParams toSql(EntityMeta<?> meta, SqlDialect dialect) {
        if (!entityType.isAssignableFrom(meta.type()) && !meta.type().isAssignableFrom(entityType)) {
            throw new EntityMappingException("Condition built for " + entityType.getName()
                    + " cannot be applied to entity " + meta.type().getName());
        }
        RenderContext context = new RenderContext(meta, dialect);
        String sql = render(context);
        return new SqlAndParams(sql, context.params.toArray());
    }

    private Condition<T> add(Node node) {
        criteria.add(new Criterion(nextIsOr, node));
        nextIsOr = false;
        return this;
    }

    private static <T> Comparison comparison(SFunction<T, ?> property, String operator, Object value) {
        return new Comparison(LambdaMetadata.resolve(property), operator, value);
    }

    private String render(RenderContext context) {
        if (criteria.isEmpty()) {
            return "";
        }
        StringBuilder sql = new StringBuilder();
        for (int i = 0; i < criteria.size(); i++) {
            Criterion criterion = criteria.get(i);
            if (i > 0) {
                sql.append(criterion.useOr ? " OR " : " AND ");
            }
            sql.append(criterion.node.render(context));
        }
        return sql.toString();
    }

    /**
     * Holds the metadata needed while rendering and collects parameters in order.
     */
    private static final class RenderContext {

        private final EntityMeta<?> meta;
        private final SqlDialect dialect;
        private final List<Object> params = new ArrayList<>();

        private RenderContext(EntityMeta<?> meta, SqlDialect dialect) {
            this.meta = meta;
            this.dialect = dialect;
        }

        private String column(LambdaMetadata.LambdaReference reference) {
            Class<?> declaring = reference.declaringType();
            if (!declaring.isAssignableFrom(meta.type()) && !meta.type().isAssignableFrom(declaring)) {
                throw new EntityMappingException("Property reference " + declaring.getSimpleName() + "::"
                        + reference.methodName() + " does not belong to entity " + meta.type().getName());
            }
            return dialect.quote(meta.requireColumn(reference.property()).columnName());
        }

        private String placeholder(Object value) {
            params.add(value);
            return "?";
        }
    }

    private record Criterion(boolean useOr, Node node) {
    }

    private sealed interface Node permits Comparison, InList, NullCheck, Between, RawSql, Group {

        String render(RenderContext context);
    }

    private record Comparison(LambdaMetadata.LambdaReference reference, String operator, Object value) implements Node {

        @Override
        public String render(RenderContext context) {
            return context.column(reference) + " " + operator + " " + context.placeholder(value);
        }
    }

    private record InList(LambdaMetadata.LambdaReference reference, List<?> values, boolean negated) implements Node {

        @Override
        public String render(RenderContext context) {
            String column = context.column(reference);
            if (values.isEmpty()) {
                return negated ? "1 = 1" : "1 = 0";
            }
            String placeholders = values.stream()
                    .map(context::placeholder)
                    .collect(Collectors.joining(", "));
            return column + (negated ? " NOT IN (" : " IN (") + placeholders + ")";
        }
    }

    private record NullCheck(LambdaMetadata.LambdaReference reference, boolean isNull) implements Node {

        @Override
        public String render(RenderContext context) {
            return context.column(reference) + (isNull ? " IS NULL" : " IS NOT NULL");
        }
    }

    private record Between(LambdaMetadata.LambdaReference reference, Object low, Object high) implements Node {

        @Override
        public String render(RenderContext context) {
            return context.column(reference) + " BETWEEN " + context.placeholder(low)
                    + " AND " + context.placeholder(high);
        }
    }

    private record RawSql(String sql, Object[] params) implements Node {

        @Override
        public String render(RenderContext context) {
            StringBuilder rendered = new StringBuilder("(").append(sql).append(")");
            for (Object param : params) {
                context.placeholder(param);
            }
            return rendered.toString();
        }
    }

    private record Group(Condition<?> condition) implements Node {

        @Override
        public String render(RenderContext context) {
            return "(" + condition.render(context) + ")";
        }
    }
}
