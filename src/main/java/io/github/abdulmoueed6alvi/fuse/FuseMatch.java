package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Where a result matched: {indices, value, key, refIndex} in Fuse.js. */
public final class FuseMatch {
    private final List<int[]> indices;
    private final String value;
    private final String key;
    private final Integer refIndex;

    FuseMatch(List<int[]> indices, String value, String key, Integer refIndex) {
        this.indices = indices;
        this.value = value;
        this.key = key;
        this.refIndex = refIndex;
    }

    /**
     * The ranges that matched, as [first, last] character positions in
     * {@link #value()} (both inclusive, in UTF-16 code units as in JavaScript).
     *
     * @return the ranges, in order
     */
    public List<int[]> indices() {
        List<int[]> copy = new ArrayList<>(indices.size());
        for (int[] range : indices) {
            copy.add(range.clone());
        }
        return Collections.unmodifiableList(copy);
    }

    /** @return the text that matched */
    public String value() {
        return value;
    }

    /** @return the key's id ("author.name"), or null for a list of strings */
    public String key() {
        return key;
    }

    /** @return for a value in an array, its position there; otherwise null */
    public Integer refIndex() {
        return refIndex;
    }

    /**
     * The match as Fuse.js gives it: {@code {indices, value, key, refIndex}}.
     *
     * @return the match as maps and lists
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> ranges = new ArrayList<>();
        for (int[] r : indices) {
            List<Object> pair = new ArrayList<>(2);
            pair.add(r[0]);
            pair.add(r[1]);
            ranges.add(pair);
        }
        m.put("indices", ranges);
        m.put("value", value);
        if (key != null) {
            m.put("key", key);
        }
        if (refIndex != null) {
            m.put("refIndex", refIndex);
        }
        return m;
    }

    @Override
    public String toString() {
        return JsonText.stringify(toMap());
    }
}
