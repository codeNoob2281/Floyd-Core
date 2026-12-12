package com.floyd.core.database.orm.meta;

import com.floyd.core.database.orm.type.TypeHandler;

/**
 * Metadata of a single mapped field: property name, column name, accessor and type handler.
 *
 * @author floyd
 */
public final class ColumnMeta {

    private final String property;
    private final String columnName;
    private final Class<?> javaType;
    private final TypeHandler<?> typeHandler;
    private final Accessor accessor;
    private final boolean id;
    private final boolean databaseGenerated;
    private final boolean insertable;
    private final boolean updatable;
    private final boolean version;

    ColumnMeta(String property,
               String columnName,
               Class<?> javaType,
               TypeHandler<?> typeHandler,
               Accessor accessor,
               boolean id,
               boolean databaseGenerated,
               boolean insertable,
               boolean updatable,
               boolean version) {
        this.property = property;
        this.columnName = columnName;
        this.javaType = javaType;
        this.typeHandler = typeHandler;
        this.accessor = accessor;
        this.id = id;
        this.databaseGenerated = databaseGenerated;
        this.insertable = insertable;
        this.updatable = updatable;
        this.version = version;
    }

    /**
     * Returns the Java property name.
     *
     * @return the property name
     */
    public String property() {
        return property;
    }

    /**
     * Returns the column name.
     *
     * @return the column name
     */
    public String columnName() {
        return columnName;
    }

    /**
     * Returns the declared Java type of the field.
     *
     * @return the field type
     */
    public Class<?> javaType() {
        return javaType;
    }

    /**
     * Returns the handler converting between the field type and the column.
     *
     * @return the type handler
     */
    public TypeHandler<?> typeHandler() {
        return typeHandler;
    }

    /**
     * Returns whether this column is the primary key.
     *
     * @return {@code true} for the primary key
     */
    public boolean isId() {
        return id;
    }

    /**
     * Returns whether the database generates the value (auto increment).
     *
     * @return {@code true} when the value is read back after an insert
     */
    public boolean isDatabaseGenerated() {
        return databaseGenerated;
    }

    /**
     * Returns whether the column is written by {@code INSERT}.
     *
     * @return {@code true} when insertable
     */
    public boolean isInsertable() {
        return insertable;
    }

    /**
     * Returns whether the column is written by {@code UPDATE}.
     *
     * @return {@code true} when updatable
     */
    public boolean isUpdatable() {
        return updatable;
    }

    /**
     * Returns whether this column is the optimistic locking version.
     *
     * @return {@code true} when annotated with {@code @Version}
     */
    public boolean isVersion() {
        return version;
    }

    /**
     * Reads the field value of an entity.
     *
     * @param entity the entity instance
     * @return the current value
     */
    public Object read(Object entity) {
        return accessor.get(entity);
    }

    /**
     * Writes the field value of an entity.
     *
     * @param entity the entity instance
     * @param value  the value to set
     */
    public void write(Object entity, Object value) {
        accessor.set(entity, value);
    }

    @Override
    public String toString() {
        return property + " -> " + columnName;
    }
}
