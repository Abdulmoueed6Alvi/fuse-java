package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One search result: {item, refIndex, matches, score} in Fuse.js.
 *
 * @param <T> the type of the documents
 */
public final class FuseResult<T> {
    private final T item;
    private final int refIndex;
    private final Double score;
    private final List<FuseMatch> matches;

    FuseResult(T item, int refIndex, Double score, List<FuseMatch> matches) {
        this.item = item;
        this.refIndex = refIndex;
        this.score = score;
        this.matches = matches == null ? null : Collections.unmodifiableList(matches);
    }

    /** @return the document */
    public T item() {
        return item;
    }

    /** @return the document's position in the list */
    public int refIndex() {
        return refIndex;
    }

    /**
     * The score: 0 is a perfect match, 1 no match at all.
     *
     * @return the score, or null unless includeScore is set (and for an empty query)
     */
    public Double score() {
        return score;
    }

    /**
     * Where the document matched.
     *
     * @return the matches, or null unless includeMatches is set (and for an empty query)
     */
    public List<FuseMatch> matches() {
        return matches;
    }

    /**
     * The result as Fuse.js gives it, without the item: {@code {refIndex, matches, score}}.
     *
     * @return the result as maps and lists
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("refIndex", refIndex);
        if (matches != null) {
            List<Object> list = new ArrayList<>();
            for (FuseMatch match : matches) {
                list.add(match.toMap());
            }
            m.put("matches", list);
        }
        if (score != null) {
            m.put("score", score);
        }
        return m;
    }

    @Override
    public String toString() {
        return "FuseResult(" + refIndex + (score == null ? "" : ", score " + Num.format(score)) + ", " + item + ")";
    }
}
