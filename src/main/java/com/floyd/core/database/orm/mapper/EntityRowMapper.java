package com.floyd.core.database.orm.mapper;

import com.floyd.core.database.orm.meta.ColumnMeta;
import com.floyd.core.database.orm.meta.EntityMeta;
import com.floyd.core.database.orm.type.TypeHandler;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Maps a row into an entity instance through its {@link EntityMeta}.
 * <p>
 * Column indexes are resolved once per result set, so a wide result set is not scanned for
 * every column of every row.
 * <p>
 * A column holding SQL {@code NULL} is not written at all, which leaves whatever the field was
 * initialised with. Two consequences are worth knowing:
 * <ul>
 *   <li>a primitive field ({@code int}, {@code boolean}) silently becomes {@code 0} /
 *       {@code false} instead of failing;</li>
 *   <li>a field declared with an initial value ({@code private int level = 1;}) keeps that value,
 *       so the entity no longer reflects the {@code NULL} stored in the database.</li>
 * </ul>
 * Use wrapper types when {@code NULL} has to stay distinguishable from a default.
 *
 * @param <T> the entity type
 * @author floyd
 */
public final class EntityRowMapper<T> implements RowMapper<T> {

    private final EntityMeta<T> meta;

    public EntityRowMapper(EntityMeta<T> meta) {
        this.meta = meta;
    }

    /**
     * Resolves the column indexes of a result set.
     *
     * @param resultSet the result set
     * @return the index of every mapped column, in metadata order
     * @throws SQLException if a column is missing from the result set
     */
    public int[] resolveIndexes(ResultSet resultSet) throws SQLException {
        List<ColumnMeta> columns = meta.columns();
        int[] indexes = new int[columns.size()];
        for (int i = 0; i < indexes.length; i++) {
            indexes[i] = resultSet.findColumn(columns.get(i).columnName());
        }
        return indexes;
    }

    @Override
    public T map(ResultSet resultSet) throws SQLException {
        return map(resultSet, resolveIndexes(resultSet));
    }

    /**
     * Maps the current row using pre-resolved indexes.
     *
     * @param resultSet the result set positioned on a row
     * @param indexes   the indexes returned by {@link #resolveIndexes(ResultSet)}
     * @return the mapped entity
     * @throws SQLException if the driver fails
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public T map(ResultSet resultSet, int[] indexes) throws SQLException {
        T entity = meta.newInstance();
        List<ColumnMeta> columns = meta.columns();
        for (int i = 0; i < indexes.length; i++) {
            ColumnMeta column = columns.get(i);
            Object value = ((TypeHandler) column.typeHandler()).read(resultSet, indexes[i]);
            if (value != null) {
                column.write(entity, value);
            }
        }
        return entity;
    }
}
