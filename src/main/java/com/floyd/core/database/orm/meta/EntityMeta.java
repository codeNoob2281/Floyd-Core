package com.floyd.core.database.orm.meta;

import com.floyd.core.database.orm.annotation.IdStrategy;
import com.floyd.core.database.orm.exception.EntityMappingException;

import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * Resolved mapping of an entity class: table name, primary key and ordered column lists.
 *
 * @param <T> the entity type
 * @author floyd
 */
public final class EntityMeta<T> {

    private final Class<T> type;
    private final String tableName;
    private final IdStrategy idStrategy;
    private final ColumnMeta idColumn;
    private final List<ColumnMeta> columns;
    private final List<ColumnMeta> insertColumns;
    private final List<ColumnMeta> updatableColumns;
    private final ColumnMeta versionColumn;
    private final Supplier<T> factory;

    EntityMeta(Class<T> type,
               String tableName,
               IdStrategy idStrategy,
               ColumnMeta idColumn,
               List<ColumnMeta> columns,
               List<ColumnMeta> insertColumns,
               List<ColumnMeta> updatableColumns,
               ColumnMeta versionColumn,
               Supplier<T> factory) {
        this.type = type;
        this.tableName = tableName;
        this.idStrategy = idStrategy;
        this.idColumn = idColumn;
        this.columns = Collections.unmodifiableList(columns);
        this.insertColumns = Collections.unmodifiableList(insertColumns);
        this.updatableColumns = Collections.unmodifiableList(updatableColumns);
        this.versionColumn = versionColumn;
        this.factory = factory;
    }

    static <T> Supplier<T> factoryOf(Class<T> type) {
        try {
            Constructor<T> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return () -> {
                try {
                    return constructor.newInstance();
                } catch (ReflectiveOperationException e) {
                    throw new EntityMappingException("Cannot instantiate entity " + type.getName(), e);
                }
            };
        } catch (NoSuchMethodException e) {
            throw new EntityMappingException("Entity " + type.getName()
                    + " must declare a no-arg constructor", e);
        }
    }

    /**
     * Returns the entity class.
     *
     * @return the entity class
     */
    public Class<T> type() {
        return type;
    }

    /**
     * Returns the table name as declared in {@code @Table}.
     *
     * @return the table name, possibly schema qualified
     */
    public String tableName() {
        return tableName;
    }

    /**
     * Returns how the primary key is produced.
     *
     * @return the id strategy
     */
    public IdStrategy idStrategy() {
        return idStrategy;
    }

    /**
     * Returns the primary key column.
     *
     * @return the id column
     */
    public ColumnMeta idColumn() {
        return idColumn;
    }

    /**
     * Returns every mapped column in declaration order.
     *
     * @return the mapped columns
     */
    public List<ColumnMeta> columns() {
        return columns;
    }

    /**
     * Returns the columns written by {@code INSERT}, generated keys excluded.
     *
     * @return the insertable columns
     */
    public List<ColumnMeta> insertColumns() {
        return insertColumns;
    }

    /**
     * Returns the columns written by {@code UPDATE}, the primary key excluded.
     *
     * @return the updatable columns
     */
    public List<ColumnMeta> updatableColumns() {
        return updatableColumns;
    }

    /**
     * Returns the optimistic locking column, or {@code null} when the entity is not versioned.
     *
     * @return the version column
     */
    public ColumnMeta versionColumn() {
        return versionColumn;
    }

    /**
     * Returns whether the entity declares an optimistic locking column.
     *
     * @return {@code true} when a {@code @Version} field exists
     */
    public boolean isVersioned() {
        return versionColumn != null;
    }

    /**
     * Creates an empty entity instance.
     *
     * @return a new instance
     */
    public T newInstance() {
        return factory.get();
    }

    /**
     * Resolves a column by property name or column name.
     *
     * @param propertyOrColumn the property or column name
     * @return the column, or {@code null} when unknown
     */
    public ColumnMeta column(String propertyOrColumn) {
        for (ColumnMeta column : columns) {
            if (column.property().equals(propertyOrColumn)) {
                return column;
            }
        }
        for (ColumnMeta column : columns) {
            if (column.columnName().equalsIgnoreCase(propertyOrColumn)) {
                return column;
            }
        }
        return null;
    }

    /**
     * Resolves a column by property name or column name, failing when unknown.
     *
     * @param propertyOrColumn the property or column name
     * @return the column
     * @throws EntityMappingException if the entity has no such column
     */
    public ColumnMeta requireColumn(String propertyOrColumn) {
        ColumnMeta column = column(propertyOrColumn);
        if (column == null) {
            throw new EntityMappingException("Entity " + type.getName() + " has no mapped property or column named '"
                    + propertyOrColumn + "', mapped properties are " + columns.stream()
                    .map(ColumnMeta::property)
                    .toList());
        }
        return column;
    }

    /**
     * Reads the primary key value of an entity.
     *
     * @param entity the entity instance
     * @return the id value, possibly {@code null}
     */
    public Object idValue(T entity) {
        return idColumn.read(entity);
    }

    /**
     * Writes the primary key value of an entity.
     *
     * @param entity the entity instance
     * @param value  the id value
     */
    public void setId(T entity, Object value) {
        idColumn.write(entity, value);
    }

    @Override
    public String toString() {
        return type.getSimpleName() + "[" + tableName + "]";
    }
}
