package com.floyd.core.database.fields;

import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;

import java.util.List;

public class FieldInteger extends Field<Integer> {

    private Integer value;

    public FieldInteger(String name) {
        super(name);
    }

    public FieldInteger(String name, Integer value) {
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
        return "INTEGER";
    }

    @Override
    public Integer getValue() {
        return value;
    }

    @Override
    public Field<Integer> setValue(Integer value) {
        this.value = value;
        return this;
    }

    public static List<String> getTypeStrings() {
        return getTypeStrings(DatabaseManager.instance.getType());
    }

    public static List<String> getTypeStrings(DatabaseType type) {
        return switch (type) {
            case MYSQL -> List.of("INT", "INTEGER", "INT(11)");
            case SQLITE -> List.of("INTEGER", "INT");
            case PGSQL -> List.of("INTEGER", "INT");
        };
    }
}
