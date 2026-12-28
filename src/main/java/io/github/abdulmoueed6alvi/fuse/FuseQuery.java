package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds logical queries for {@link Fuse#search(Map)}, the same objects
 * Fuse.js takes:
 *
 * <pre>{@code
 * fuse.search(FuseQuery.and(
 *     FuseQuery.key("author.name", "scalzi"),
 *     FuseQuery.or(FuseQuery.key("title", "war"), FuseQuery.key("title", "^old"))));
 * // the same as {$and: [{"author.name": "scalzi"}, {$or: [{title: "war"}, {title: "^old"}]}]}
 * }</pre>
 *
 * A plain map works too: {@code Map.of("title", "old", "author.name", "john")}
 * means both keys must match, as in Fuse.js.
 */
public final class FuseQuery {
    private FuseQuery() {
    }

    /**
     * {@code {key: pattern}}: the pattern in one key.
     *
     * @param key the key's id ("author.name")
     * @param pattern what to search for
     * @return the query
     */
    public static Map<String, Object> key(String key, String pattern) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(key, pattern);
        return m;
    }

    /**
     * {@code {$path: path, $val: pattern}}: the pattern in a key given by its path.
     *
     * @param path the property names, for names that contain dots
     * @param pattern what to search for
     * @return the query
     */
    public static Map<String, Object> path(List<String> path, String pattern) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(LogicalQuery.PATH, new ArrayList<>(path));
        m.put(LogicalQuery.PATTERN, pattern);
        return m;
    }

    /**
     * {@code {$and: [...]}}: every part must match. A part may also be a plain
     * string, which is searched in every key.
     *
     * @param parts the parts
     * @return the query
     */
    public static Map<String, Object> and(Object... parts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(LogicalQuery.AND, new ArrayList<>(Arrays.asList(parts)));
        return m;
    }

    /**
     * {@code {$or: [...]}}: any part may match.
     *
     * @param parts the parts
     * @return the query
     */
    public static Map<String, Object> or(Object... parts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(LogicalQuery.OR, new ArrayList<>(Arrays.asList(parts)));
        return m;
    }
}
