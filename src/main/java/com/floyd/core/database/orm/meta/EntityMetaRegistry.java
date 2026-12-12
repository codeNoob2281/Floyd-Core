package com.floyd.core.database.orm.meta;

import com.floyd.core.database.orm.annotation.Column;
import com.floyd.core.database.orm.annotation.Convert;
import com.floyd.core.database.orm.annotation.EnumType;
import com.floyd.core.database.orm.annotation.Enumerated;
import com.floyd.core.database.orm.annotation.Id;
import com.floyd.core.database.orm.annotation.IdStrategy;
import com.floyd.core.database.orm.annotation.Table;
import com.floyd.core.database.orm.annotation.Version;
import com.floyd.core.database.orm.converter.ValueConverter;
import com.floyd.core.database.orm.exception.EntityMappingException;
import com.floyd.core.database.orm.type.TypeHandler;
import com.floyd.core.database.orm.type.TypeHandlerRegistry;
import com.floyd.core.database.orm.type.handler.ConvertedTypeHandler;
import com.floyd.core.database.orm.type.handler.EnumTypeHandler;
import org.springframework.core.ResolvableType;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds and caches {@link EntityMeta} instances. Reflection happens once per class, the
 * resulting metadata is immutable and shared across sessions.
 *
 * @author floyd
 */
public class EntityMetaRegistry {

    private final TypeHandlerRegistry typeHandlers;
    private final NamingStrategy namingStrategy;
    private final Map<Class<?>, EntityMeta<?>> cache = new ConcurrentHashMap<>();

    public EntityMetaRegistry() {
        this(new TypeHandlerRegistry(), new SnakeCaseNamingStrategy());
    }

    /**
     * Creates a registry with the given handler registry and the default snake case naming.
     *
     * @param typeHandlers the type handler registry shared with sessions
     */
    public EntityMetaRegistry(TypeHandlerRegistry typeHandlers) {
        this(typeHandlers, new SnakeCaseNamingStrategy());
    }

    public EntityMetaRegistry(TypeHandlerRegistry typeHandlers, NamingStrategy namingStrategy) {
        this.typeHandlers = typeHandlers;
        this.namingStrategy = namingStrategy;
    }

    /**
     * Returns the metadata of an entity, building it on first use.
     *
     * @param type the entity class
     * @param <T>  the entity type
     * @return the metadata
     * @throws EntityMappingException if the class cannot be mapped
     */
    @SuppressWarnings("unchecked")
    public <T> EntityMeta<T> require(Class<T> type) {
        if (type == null) {
            throw new IllegalArgumentException("Entity type must not be null");
        }
        return (EntityMeta<T>) cache.computeIfAbsent(type, this::build);
    }

    /**
     * Drops every cached metadata, required when plugins are reloaded so classes can be collected.
     */
    public void clear() {
        cache.clear();
    }

    /**
     * Returns the type handler registry used to resolve field types.
     *
     * @return the registry
     */
    public TypeHandlerRegistry typeHandlers() {
        return typeHandlers;
    }

    /**
     * Returns the naming strategy used for fields without {@code @Column}.
     *
     * @return the naming strategy
     */
    public NamingStrategy namingStrategy() {
        return namingStrategy;
    }

    private EntityMeta<?> build(Class<?> type) {
        Table table = type.getAnnotation(Table.class);
        if (table == null) {
            throw new EntityMappingException("Entity " + type.getName() + " is missing @Table");
        }
        if (table.value() == null || table.value().isBlank()) {
            throw new EntityMappingException("Entity " + type.getName() + " declares a blank @Table name");
        }
        validateEntityClass(type);

        List<ColumnMeta> columns = new ArrayList<>();
        Set<String> columnNames = new HashSet<>();
        ColumnMeta idColumn = null;
        IdStrategy idStrategy = null;
        ColumnMeta versionColumn = null;

        for (Class<?> current : hierarchyOf(type)) {
            for (Field field : current.getDeclaredFields()) {
                if (shouldSkip(field)) {
                    continue;
                }
                Column column = field.getAnnotation(Column.class);
                String columnName = column != null && !column.value().isBlank()
                        ? column.value()
                        : namingStrategy.toColumnName(field.getName());
                if (!columnNames.add(columnName)) {
                    throw new EntityMappingException("Entity " + type.getName()
                            + " maps more than one field to column '" + columnName + "'");
                }

                Id id = field.getAnnotation(Id.class);
                boolean isId = id != null;
                if (isId) {
                    if (idColumn != null) {
                        throw new EntityMappingException("Entity " + type.getName()
                                + " declares more than one @Id field");
                    }
                    idStrategy = id.strategy();
                    validateIdStrategy(type, field, idStrategy);
                }

                Version version = field.getAnnotation(Version.class);
                boolean isVersion = version != null;
                if (isVersion) {
                    if (isId) {
                        throw new EntityMappingException("Entity " + type.getName()
                                + " cannot mark the @Id field '" + field.getName() + "' as @Version");
                    }
                    if (versionColumn != null) {
                        throw new EntityMappingException("Entity " + type.getName()
                                + " declares more than one @Version field");
                    }
                    validateVersionField(type, field);
                }

                boolean databaseGenerated = isId && idStrategy == IdStrategy.AUTO;
                boolean insertable = !databaseGenerated && (column == null || column.insertable());
                // The version column participates in UPDATE, but its new value is rendered as an
                // expression (version + 1) rather than a bound parameter, so it must not be part
                // of the bound SET list. SqlGenerator knows it through EntityMeta#versionColumn.
                boolean updatable = !isId && !isVersion && (column == null || column.updatable());
                TypeHandler<?> typeHandler = resolveTypeHandler(field);

                ColumnMeta meta = new ColumnMeta(field.getName(), columnName, field.getType(), typeHandler,
                        Accessor.of(field), isId, databaseGenerated, insertable, updatable, isVersion);
                columns.add(meta);
                if (isId) {
                    idColumn = meta;
                }
                if (isVersion) {
                    versionColumn = meta;
                }
            }
        }

        if (idColumn == null) {
            throw new EntityMappingException("Entity " + type.getName() + " is missing an @Id field");
        }

        List<ColumnMeta> insertColumns = columns.stream().filter(ColumnMeta::isInsertable).toList();
        List<ColumnMeta> updatableColumns = columns.stream().filter(ColumnMeta::isUpdatable).toList();

        @SuppressWarnings({"unchecked", "rawtypes"})
        EntityMeta<?> meta = new EntityMeta(type, table.value(), idStrategy, idColumn, columns,
                insertColumns, updatableColumns, versionColumn, EntityMeta.factoryOf(type));
        return meta;
    }

    private static void validateEntityClass(Class<?> type) {
        if (type.isInterface() || type.isAnnotation() || type.isEnum() || type.isArray() || type.isPrimitive()) {
            throw new EntityMappingException("Entity " + type.getName() + " must be a concrete class");
        }
        if (Modifier.isAbstract(type.getModifiers())) {
            throw new EntityMappingException("Entity " + type.getName() + " must not be abstract");
        }
    }

    private static void validateIdStrategy(Class<?> entityType, Field field, IdStrategy strategy) {
        Class<?> fieldType = field.getType();
        boolean valid = switch (strategy) {
            case AUTO -> fieldType == Long.class || fieldType == long.class
                    || fieldType == Integer.class || fieldType == int.class;
            case UUID -> fieldType == UUID.class;
            case SNOWFLAKE -> fieldType == Long.class || fieldType == long.class;
            case INPUT -> true;
        };
        if (!valid) {
            throw new EntityMappingException("Entity " + entityType.getName() + " declares @Id(strategy = "
                    + strategy + ") on " + field.getName() + " of type " + fieldType.getSimpleName()
                    + ", which is not supported by that strategy");
        }
    }

    private static void validateVersionField(Class<?> entityType, Field field) {
        Class<?> fieldType = field.getType();
        boolean valid = fieldType == Long.class || fieldType == long.class
                || fieldType == Integer.class || fieldType == int.class;
        if (!valid) {
            throw new EntityMappingException("Entity " + entityType.getName() + " declares @Version on "
                    + field.getName() + " of type " + fieldType.getSimpleName()
                    + ", which is not supported; use long, Long, int or Integer");
        }
    }

    private static boolean shouldSkip(Field field) {
        int modifiers = field.getModifiers();
        if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic()) {
            return true;
        }
        Column column = field.getAnnotation(Column.class);
        return column != null && column.ignore();
    }

    private static List<Class<?>> hierarchyOf(Class<?> type) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            hierarchy.add(0, current);
        }
        return hierarchy;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private TypeHandler<?> resolveTypeHandler(Field field) {
        Convert convert = field.getAnnotation(Convert.class);
        if (convert != null) {
            Class<? extends ValueConverter<?, ?>> converterType = convert.value();
            ValueConverter converter = instantiateConverter(converterType);
            Class<?> columnType = ResolvableType.forClass(converterType)
                    .as(ValueConverter.class)
                    .getGeneric(1)
                    .resolve();
            if (columnType == null) {
                throw new EntityMappingException("Converter " + converterType.getName()
                        + " used on " + field.getName() + " does not declare its column type");
            }
            return new ConvertedTypeHandler(converter, typeHandlers.require(columnType));
        }
        if (field.getType().isEnum()) {
            Enumerated enumerated = field.getAnnotation(Enumerated.class);
            EnumType storage = enumerated == null ? EnumType.NAME : enumerated.value();
            return new EnumTypeHandler(field.getType().asSubclass(Enum.class), storage);
        }
        if (field.getAnnotation(Enumerated.class) != null) {
            throw new EntityMappingException("Field " + field.getName() + " of " + field.getDeclaringClass().getName()
                    + " declares @Enumerated but is not an enum");
        }
        return typeHandlers.require(field.getType());
    }

    @SuppressWarnings("rawtypes")
    private static ValueConverter instantiateConverter(Class<? extends ValueConverter<?, ?>> converterType) {
        try {
            var constructor = converterType.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new EntityMappingException("Converter " + converterType.getName()
                    + " must declare a no-arg constructor", e);
        }
    }
}
