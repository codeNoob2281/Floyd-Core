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
        return new LambdaReference(declaringType(lambda), property, methodName);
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

    private static Class<?> declaringType(SerializedLambda lambda) {
        String className = lambda.getImplClass().replace('/', '.');
        try {
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            if (classLoader == null) {
                classLoader = LambdaMetadata.class.getClassLoader();
            }
            return Class.forName(className, false, classLoader);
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
