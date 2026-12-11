package com.floyd.core.database.fields;

import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;

import java.util.List;

public class FieldLong extends Field<Long> {

    private Long value;

    public FieldLong(String name) {
        super(name);
    }

    public FieldLong(String name, Long value) {
        super(name);
        this.value = value;
    }

    @Override
    public String getSqlTypeStr() {
        return getTypeStrings().get(0);
    }

    @Override
    public String getSqlTypeStr(DatabaseType type) {
        return getTypeStrings(type).get(0);
    }

    @Override
    public String getUnifyTypeStr() {
        return "LONG";
    }

    @Override
    public Long getValue() {
        return value;
    }

    @Override
    public Field<Long> setValue(Long value) {
        this.value = value;
        return this;
    }

    public static List<String> getTypeStrings() {
        return getTypeStrings(DatabaseManager.instance.getType());
    }

    public static List<String> getTypeStrings(DatabaseType type) {
        return switch (type) {
            case MYSQL -> List.of("BIGINT");
            case SQLITE -> List.of("BIGINT");
            case PGSQL -> List.of("BIGINT");
        };
    }
}
