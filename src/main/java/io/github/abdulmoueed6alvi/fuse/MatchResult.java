package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What {@link Fuse#match(String, String, FuseOptions)} found: {isMatch, score, indices} in Fuse.js. */
public final class MatchResult {
    private final boolean isMatch;
    private final double score;
    private final List<int[]> indices;
    private final boolean hasInverse;

    MatchResult(SearchResult r) {
        this.isMatch = r.isMatch;
        this.score = r.score;
        this.indices = r.indices;
        this.hasInverse = r.hasInverse;
    }

    /** @return whether the pattern matched */
    public boolean isMatch() {
        return isMatch;
    }

    /** @return the score: 0 is a perfect match, 1 no match */
    public double score() {
        return score;
    }

    /** @return the ranges that matched, or null unless includeMatches is set */
    public List<int[]> indices() {
        if (indices == null) {
            return null;
        }
        List<int[]> copy = new ArrayList<>();
        for (int[] r : indices) {
            copy.add(r.clone());
        }
        return Collections.unmodifiableList(copy);
    }

    /**
     * The result as Fuse.js gives it: {@code {isMatch, score, hasInverse, indices}}.
     *
     * @return the result as maps and lists
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("isMatch", isMatch);
        m.put("score", score);
        if (hasInverse) {
            m.put("hasInverse", true);
        }
        if (indices != null) {
            List<Object> ranges = new ArrayList<>();
            for (int[] r : indices) {
                List<Object> pair = new ArrayList<>(2);
                pair.add(r[0]);
                pair.add(r[1]);
                ranges.add(pair);
            }
            m.put("indices", ranges);
        }
        return m;
    }

    @Override
    public String toString() {
        return JsonText.stringify(toMap());
    }
}
