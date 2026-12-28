package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fuse.js's parse: a logical query ($and, $or, {key: pattern}, {$path, $val}) as a tree. */
final class LogicalQuery {
    static final String AND = "$and";
    static final String OR = "$or";
    static final String PATH = "$path";
    static final String PATTERN = "$val";

    /** A leaf (searcher set) or an operator with children. */
    static final class Node {
        final List<Node> children;
        final String operator;
        final String keyId;
        final Searcher searcher;

        Node(List<Node> children, String operator) {
            this.children = children;
            this.operator = operator;
            this.keyId = null;
            this.searcher = null;
        }

        Node(String keyId, Searcher searcher) {
            this.children = null;
            this.operator = null;
            this.keyId = keyId;
            this.searcher = searcher;
        }

        boolean isLeaf() {
            return children == null;
        }
    }

    private final FuseOptions options;

    private LogicalQuery(FuseOptions options) {
        this.options = options;
    }

    static Node parse(Object query, FuseOptions options) {
        LogicalQuery p = new LogicalQuery(options);
        if (!isExpression(query)) {
            query = convertToExplicit(query);
        }
        return p.next(query);
    }

    private static List<String> keys(Object query) {
        List<String> out = new ArrayList<>();
        if (query instanceof Map) {
            for (Object k : ((Map<?, ?>) query).keySet()) {
                out.add(String.valueOf(k));
            }
            return JsonText.order(out);
        }
        if (Js.isArray(query)) {
            int n = Js.items(query).size();
            for (int i = 0; i < n; i++) {
                out.add(Integer.toString(i));
            }
        }
        return out;
    }

    private static Object get(Object query, String key) {
        if (query instanceof Map) {
            return ((Map<?, ?>) query).get(key);
        }
        if (Js.isArray(query)) {
            return Js.prop(query, key);
        }
        return null;
    }

    private static boolean isExpression(Object query) {
        return Js.truthy(get(query, AND)) || Js.truthy(get(query, OR));
    }

    private static boolean isPath(Object query) {
        return Js.truthy(get(query, PATH));
    }

    private static boolean isLeaf(Object query) {
        return !Js.isArray(query) && (query instanceof Map) && !isExpression(query);
    }

    private static Object convertToExplicit(Object query) {
        List<Object> parts = new ArrayList<>();
        for (String key : keys(query)) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put(key, get(query, key));
            parts.add(one);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(AND, parts);
        return out;
    }

    private Node next(Object query) {
        if (Js.isString(query)) {
            return new Node((String) null, Searcher.create(query.toString(), options, null));
        }
        if (query == null) {
            throw new IllegalStateException("Cannot convert undefined or null to object");
        }
        List<String> keys = keys(query);
        boolean isQueryPath = isPath(query);
        if (!isQueryPath && keys.size() > 1 && !isExpression(query)) {
            return next(convertToExplicit(query));
        }
        if (isLeaf(query)) {
            Object key = isQueryPath ? get(query, PATH) : (keys.isEmpty() ? null : keys.get(0));
            Object pattern = isQueryPath ? get(query, PATTERN) : (key == null ? null : get(query, (String) key));
            if (!Js.isString(pattern)) {
                throw new FuseException("Invalid value for key " + (key == null ? "undefined" : Js.string(key)));
            }
            String keyId = Js.isArray(key) ? Key.id(key) : Js.string(key);
            return new Node(keyId, Searcher.create(pattern.toString(), options, null));
        }
        List<Node> children = new ArrayList<>();
        Node node = new Node(children, keys.isEmpty() ? null : keys.get(0));
        for (String key : keys) {
            Object value = get(query, key);
            if (Js.isArray(value)) {
                for (Object item : Js.items(value)) {
                    children.add(next(item));
                }
            }
        }
        return node;
    }
}
