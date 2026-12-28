package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** A key as Fuse.js keeps it: {path, id, weight, src, getFn}. */
final class Key {
    static final String MISSING_NAME = "Missing name property in key";

    final List<String> path;
    final String id;
    double weight;
    final Object src;
    final Function<Object, ?> getFn;
    /** For a key read from a saved index: the JSON object, written back as it was. */
    final Map<String, Object> json;

    Key(List<String> path, String id, double weight, Object src, Function<Object, ?> getFn, Map<String, Object> json) {
        this.path = path;
        this.id = id;
        this.weight = weight;
        this.src = src;
        this.getFn = getFn;
        this.json = json;
    }

    /** Fuse.js's createKey. */
    static Key create(Object spec) {
        if (spec instanceof FuseKey) {
            FuseKey k = (FuseKey) spec;
            double weight = 1;
            if (k.weight != null) {
                weight = k.weight;
                if (weight <= 0) {
                    throw new FuseException(weightError(k.name));
                }
            }
            return new Key(path(k.name), id(k.name), weight, k.name, k.getFn, null);
        }
        if (Js.isString(spec) || Js.isArray(spec)) {
            return new Key(path(spec), id(spec), 1, spec, null, null);
        }
        if (spec instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) spec;
            if (!m.containsKey("name")) {
                throw new FuseException(MISSING_NAME);
            }
            Object name = m.get("name");
            double weight = 1;
            if (m.containsKey("weight")) {
                Object w = m.get("weight");
                if (!(w instanceof Number) || ((Number) w).doubleValue() <= 0) {
                    throw new FuseException(weightError(name));
                }
                weight = ((Number) w).doubleValue();
            }
            Object fn = m.get("getFn");
            @SuppressWarnings("unchecked")
            Function<Object, ?> getFn = fn instanceof Function ? (Function<Object, ?>) fn : null;
            if (!(Js.isString(name) || Js.isArray(name))) {
                throw new FuseException("Property 'name' in key must be a string or a list of strings");
            }
            return new Key(path(name), id(name), weight, name, getFn, null);
        }
        throw new FuseException(MISSING_NAME);
    }

    /** A key from a saved index: {path, id, weight, src}. */
    static Key fromJson(Object value) {
        if (!(value instanceof Map)) {
            throw new FuseException("Each key in a saved index must be an object");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
            m.put(String.valueOf(e.getKey()), e.getValue());
        }
        m.remove("getFn");
        Object p = m.get("path");
        List<String> path = null;
        if (Js.isArray(p)) {
            path = new ArrayList<>();
            for (Object part : Js.items(p)) {
                path.add(Js.string(part));
            }
        }
        Object id = m.get("id");
        Object w = m.get("weight");
        double weight = w instanceof Number ? ((Number) w).doubleValue() : Double.NaN;
        return new Key(path, id == null ? null : Js.string(id), weight, m.get("src"), null, m);
    }

    static String weightError(Object name) {
        return "Property 'weight' in key '" + id(name) + "' must be a positive integer";
    }

    static List<String> path(Object name) {
        if (Js.isArray(name)) {
            List<String> out = new ArrayList<>();
            for (Object part : Js.items(name)) {
                out.add(Js.string(part));
            }
            return out;
        }
        return Arrays.asList(name.toString().split("\\.", -1));
    }

    static String id(Object name) {
        if (Js.isArray(name)) {
            return String.join(".", path(name));
        }
        return String.valueOf(name);
    }

    /** The key as an index saves it, without its getter. */
    Map<String, Object> toMap() {
        if (json != null) {
            return json;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", path);
        m.put("id", id);
        m.put("weight", weight);
        m.put("src", Js.isArray(src) ? Js.items(src) : src);
        return m;
    }
}
