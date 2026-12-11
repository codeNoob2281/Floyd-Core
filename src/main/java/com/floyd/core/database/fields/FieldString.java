package com.floyd.core.database.fields;

import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;

import java.util.List;

public class FieldString extends Field<String> {

    private String value;

    public FieldString(String name) {
        super(name);
    }

    public FieldString(String name, String value) {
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
        return "STRING";
    }

    @Override
    public String getValue() {
        return value;
    }

    @Override
    public Field<String> setValue(String value) {
        this.value = value;
        return this;
    }

    public static List<String> getTypeStrings() {
        return getTypeStrings(DatabaseManager.instance.getType());
    }

    public static List<String> getTypeStrings(DatabaseType type) {
        return switch (type) {
            case MYSQL -> List.of("VARCHAR(255)", "VARCHAR", "TEXT");
            case SQLITE -> List.of("TEXT", "VARCHAR", "VARCHAR(36)");
            case PGSQL -> List.of("TEXT", "VARCHAR", "CHARACTER VARYING");
        };
    }
}
