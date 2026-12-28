package io.github.abdulmoueed6alvi.fuse;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads document fields: doc[name] in JavaScript. */
final class Fields {
    private static final Map<Class<?>, Map<String, Object>> ACCESSORS = new ConcurrentHashMap<>();
    private static final Object NONE = new Object();

    private Fields() {
    }

    /** document[fieldName]: a Map's key, a record component, a public field or a getter. */
    static Object read(Object document, String fieldName) {
        if (document == null) {
            throw new FuseException("Fuse: cannot read field \"" + fieldName + "\" of null");
        }
        if (document instanceof Map) {
            return ((Map<?, ?>) document).get(fieldName);
        }
        Object accessor = ACCESSORS.computeIfAbsent(document.getClass(), c -> new ConcurrentHashMap<>())
            .computeIfAbsent(fieldName, name -> findAccessor(document.getClass(), name));
        try {
            if (accessor instanceof Method) {
                return ((Method) accessor).invoke(document);
            }
            if (accessor instanceof Field) {
                return ((Field) accessor).get(document);
            }
        } catch (ReflectiveOperationException e) {
            throw new FuseException("Fuse: cannot read field \"" + fieldName + "\": " + e);
        }
        return null;
    }

    private static Object findAccessor(Class<?> type, String name) {
        if (name.isEmpty()) {
            return NONE;
        }
        String capital = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String candidate : new String[] {name, "get" + capital, "is" + capital}) {
            try {
                Method m = type.getMethod(candidate);
                if (m.getReturnType() != void.class && !Modifier.isStatic(m.getModifiers())
                    && m.getDeclaringClass() != Object.class && (!candidate.equals(name) || isRecordAccessor(type, name))) {
                    m.setAccessible(true);
                    return m;
                }
            } catch (NoSuchMethodException | RuntimeException e) {
                // try the next form
            }
        }
        try {
            Field f = type.getField(name);
            if (!Modifier.isStatic(f.getModifiers())) {
                return f;
            }
        } catch (NoSuchFieldException e) {
            // no such field
        }
        return NONE;
    }

    // Records (Java 16+) without compiling against them: a component accessor is
    // a public no-argument method with the field's name.
    private static boolean isRecordAccessor(Class<?> type, String name) {
        Class<?> parent = type.getSuperclass();
        if (parent != null && parent.getName().equals("java.lang.Record")) {
            return true;
        }
        try {
            Field f = type.getDeclaredField(name);
            return !Modifier.isStatic(f.getModifiers());
        } catch (NoSuchFieldException e) {
            return false;
        }
    }
}
