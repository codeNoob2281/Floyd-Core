package com.floyd.core.database.orm.query;

import com.floyd.core.database.orm.exception.OrmException;

import java.beans.Introspector;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;

/**
 * Extracts the property name and declaring type out of a method reference.
 *
 * @author floyd
 */
final class LambdaMetadata {

    private LambdaMetadata() {
    }

    /**
     * Resolves the property behind a method reference.
     *
     * @param function the method reference, for example {@code PlayerData::getLevel}
     * @return the resolved reference
     */
    static LambdaReference resolve(SFunction<?, ?> function) {
        if (function == null) {
            throw new IllegalArgumentException("Property reference must not be null");
        }
        SerializedLambda lambda = serializedLambda(function);
        String methodName = lambda.getImplMethodName();
        String property = toPropertyName(methodName);
        if (property.isEmpty()) {
            throw new OrmException("Cannot resolve a property from method reference '" + methodName
                    + "', use a getter such as Entity::getLevel");
        }
        return new LambdaReference(declaringType(function, lambda), property, methodName);
    }

    private static SerializedLambda serializedLambda(SFunction<?, ?> function) {
        try {
            Method writeReplace = function.getClass().getDeclaredMethod("writeReplace");
            writeReplace.setAccessible(true);
            return (SerializedLambda) writeReplace.invoke(function);
        } catch (ReflectiveOperationException e) {
            throw new OrmException("Cannot inspect the method reference, it must be a lambda or method "
                    + "reference declared on an entity, not an anonymous class", e);
        }
    }

    /**
     * Loads the entity class named by a method reference.
     * <p>
     * The thread context class loader is not used first on purpose: on a Bukkit main thread it is
     * the server class loader, which cannot see plugin classes, so a {@code Entity::getField}
     * reference declared inside a plugin would fail with {@code ClassNotFoundException}. The
     * lambda's own class loader is the plugin loader and resolves the entity reliably; the
     * context loader and this library's loader stay as fallbacks.
     *
     * @param function the method reference, whose synthetic class belongs to the caller's loader
     * @param lambda   the serialized lambda carrying the declaring class name
     * @return the declaring entity class
     */
    private static Class<?> declaringType(SFunction<?, ?> function, SerializedLambda lambda) {
        String className = lambda.getImplClass().replace('/', '.');
        ClassLoader[] candidates = {
                function.getClass().getClassLoader(),
                Thread.currentThread().getContextClassLoader(),
                LambdaMetadata.class.getClassLoader()
        };
        for (ClassLoader classLoader : candidates) {
            if (classLoader == null) {
                continue;
            }
            try {
                return Class.forName(className, false, classLoader);
            } catch (ClassNotFoundException ignored) {
                // Try the next candidate loader
            }
        }
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            throw new OrmException("Cannot resolve the entity class '" + className
                    + "' of the method reference", e);
        }
    }

    private static String toPropertyName(String methodName) {
        if (methodName.startsWith("get") && methodName.length() > 3) {
            return Introspector.decapitalize(methodName.substring(3));
        }
        if (methodName.startsWith("is") && methodName.length() > 2) {
            return Introspector.decapitalize(methodName.substring(2));
        }
        return methodName;
    }

    /**
     * Resolved method reference.
     *
     * @param declaringType the class declaring the method
     * @param property      the property name
     * @param methodName    the referenced method name, kept for error messages
     */
    record LambdaReference(Class<?> declaringType, String property, String methodName) {
    }
}
