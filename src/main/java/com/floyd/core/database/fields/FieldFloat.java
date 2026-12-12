package com.floyd.core.database.fields;


import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;

import java.util.List;


public class FieldFloat extends Field<Float> {

    private Float value;

    public FieldFloat(String name) {
        super(name);
    }

    public FieldFloat(String name, Float value) {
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
        return "FLOAT";
    }

    @Override
    public Float getValue() {
        return value;
    }

    @Override
    public Field<Float> setValue(Float value) {
        this.value = value;
        return this;
    }

    public static List<String> getTypeStrings() {
        return getTypeStrings(DatabaseManager.instance.getType());
    }

    public static List<String> getTypeStrings(DatabaseType type) {
        return switch (type) {
            case MYSQL -> List.of("FLOAT");
            case SQLITE -> List.of("REAL");
            case PGSQL -> List.of("REAL");
        };
    }
}
