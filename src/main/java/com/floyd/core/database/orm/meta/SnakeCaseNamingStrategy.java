package com.floyd.core.database.orm.meta;

/**
 * Converts camel case properties into snake case columns, the convention used by the
 * existing hand written tables ({@code player_uuid}, {@code updated_at}).
 *
 * @author floyd
 */
public class SnakeCaseNamingStrategy implements NamingStrategy {

    @Override
    public String toColumnName(String property) {
        if (property == null || property.isEmpty()) {
            throw new IllegalArgumentException("Property name must not be blank");
        }
        StringBuilder column = new StringBuilder(property.length() + 4);
        for (int i = 0; i < property.length(); i++) {
            char current = property.charAt(i);
            if (Character.isUpperCase(current)) {
                boolean previousIsLowerOrDigit = i > 0
                        && (Character.isLowerCase(property.charAt(i - 1)) || Character.isDigit(property.charAt(i - 1)));
                boolean partOfAcronym = i > 0
                        && Character.isUpperCase(property.charAt(i - 1))
                        && i + 1 < property.length()
                        && Character.isLowerCase(property.charAt(i + 1));
                if (previousIsLowerOrDigit || partOfAcronym) {
                    column.append('_');
                }
                column.append(Character.toLowerCase(current));
            } else {
                column.append(current);
            }
        }
        return column.toString();
    }
}
