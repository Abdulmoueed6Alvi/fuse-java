package io.github.abdulmoueed6alvi.fuse;

import java.lang.reflect.Array;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Values as JavaScript sees them: property reads, arrays and String(value). */
final class Js {
    private Js() {
    }

    /** A value in an array that Fuse's get found, with its position: {v, i} in Fuse.js. */
    static final class Indexed {
        final Object v;
        final int i;

        Indexed(Object v, int i) {
            this.v = v;
            this.i = i;
        }
    }

    static boolean isString(Object o) {
        return o instanceof String || o instanceof Character;
    }

    static boolean isArray(Object o) {
        return o instanceof Collection || (o != null && o.getClass().isArray());
    }

    static List<Object> items(Object listOrArray) {
        if (listOrArray instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) listOrArray;
            return list;
        }
        List<Object> out = new ArrayList<>();
        if (listOrArray instanceof Collection) {
            out.addAll((Collection<?>) listOrArray);
        } else {
            int n = Array.getLength(listOrArray);
            for (int i = 0; i < n; i++) {
                out.add(Array.get(listOrArray, i));
            }
        }
        return out;
    }

    /** obj[key]: a Map's entry, an array's element or length, a string's character or length, or a field or getter. */
    static Object prop(Object obj, String key) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof Map) {
            return ((Map<?, ?>) obj).get(key);
        }
        if (obj instanceof Indexed) {
            Indexed ix = (Indexed) obj;
            return key.equals("v") ? ix.v : key.equals("i") ? (Object) ix.i : null;
        }
        if (isString(obj)) {
            String s = obj.toString();
            if (key.equals("length")) {
                return s.length();
            }
            if (JsonText.isIndexKey(key)) {
                long i = Long.parseLong(key);
                return i < s.length() ? String.valueOf(s.charAt((int) i)) : null;
            }
            return null;
        }
        if (isArray(obj)) {
            List<Object> list = items(obj);
            if (key.equals("length")) {
                return list.size();
            }
            if (JsonText.isIndexKey(key)) {
                long i = Long.parseLong(key);
                return i < list.size() ? list.get((int) i) : null;
            }
            return null;
        }
        if (obj instanceof Number || obj instanceof Boolean) {
            return null;
        }
        return Fields.read(obj, key);
    }

    /** Whether Fuse's get stops at this value and keeps it as text: a string, number, boolean or bigint. */
    static boolean isPrimitive(Object o) {
        return isString(o) || o instanceof Number || o instanceof Boolean;
    }

    /** Fuse.js's toString: "" for null, "-0" for negative zero, otherwise String(value). */
    static String toString(Object value) {
        if (value instanceof Double && (Double) value == 0 && 1 / (Double) value < 0) {
            return "-0";
        }
        if (value instanceof Float && (Float) value == 0 && 1 / (Float) value < 0) {
            return "-0";
        }
        return string(value);
    }

    /** String(value), with null as "" (as arrays join their null elements). */
    static String string(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String) {
            return (String) value;
        }
        if (value instanceof Character || value instanceof Boolean || value instanceof BigInteger) {
            return value.toString();
        }
        if (value instanceof Number) {
            return Num.format((Number) value);
        }
        if (value instanceof Indexed) {
            return "[object Object]";
        }
        if (isArray(value)) {
            StringBuilder out = new StringBuilder();
            boolean first = true;
            for (Object item : items(value)) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                out.append(string(item));
            }
            return out.toString();
        }
        if (value instanceof Map) {
            return "[object Object]";
        }
        return value.toString();
    }

    /** Whether a value is truthy in JavaScript. */
    static boolean truthy(Object v) {
        if (v == null || Boolean.FALSE.equals(v)) {
            return false;
        }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            return d != 0 && !Double.isNaN(d);
        }
        if (v instanceof String) {
            return !((String) v).isEmpty();
        }
        return true;
    }
}
