package com.floyd.core.database.fields;

import com.floyd.core.database.DatabaseManager;
import com.floyd.core.database.DatabaseType;

import java.sql.Timestamp;
import java.util.List;

public class FieldTimestamp extends Field<Timestamp> {

    private Timestamp value;

    public FieldTimestamp(String name) {
        super(name);
    }

    public FieldTimestamp(String name, Timestamp value) {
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
        return "TIMESTAMP";
    }

    @Override
    public Timestamp getValue() {
        return value;
    }

    @Override
    public Field<Timestamp> setValue(Timestamp value) {
        this.value = value;
        return this;
    }

    public static List<String> getTypeStrings() {
        return getTypeStrings(DatabaseManager.instance.getType());
    }

    public static List<String> getTypeStrings(DatabaseType type) {
        return switch (type) {
            case MYSQL -> List.of("DATETIME");
            case SQLITE -> List.of("TIMESTAMP");
            case PGSQL -> List.of("TIMESTAMP", "TIMESTAMP WITHOUT TIME ZONE");
        };
    }
}
