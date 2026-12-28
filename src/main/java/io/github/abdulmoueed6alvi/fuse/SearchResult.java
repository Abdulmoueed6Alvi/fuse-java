package io.github.abdulmoueed6alvi.fuse;

import java.util.List;
import java.util.Set;

/** What a searcher found in one text: {isMatch, score, indices, ...} in Fuse.js. */
final class SearchResult {
    boolean isMatch;
    double score;
    List<int[]> indices;
    boolean hasInverse;
    Integer matchedMask;
    Set<Integer> matchedTerms;
    Integer termCount;

    SearchResult(boolean isMatch, double score) {
        this.isMatch = isMatch;
        this.score = score;
    }

    static SearchResult noMatch() {
        return new SearchResult(false, 1);
    }
}
