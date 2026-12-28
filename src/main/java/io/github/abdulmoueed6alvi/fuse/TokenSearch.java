package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fuse.js's token search: each word of the query is searched on its own and
 * weighted by how rare it is in the collection (BM25-style inverse document
 * frequency).
 */
final class TokenSearch implements Searcher {
    private final FuseOptions options;
    private final List<BitapSearch> termSearchers = new ArrayList<>();
    private final List<Double> idfWeights = new ArrayList<>();
    private final boolean combineAll;
    private final int numTerms;
    private final boolean useMask;

    TokenSearch(String pattern, FuseOptions options, InvertedIndex inverted) {
        this.options = options;
        Analyzer analyzer = new Analyzer(options);
        List<String> queryTerms = analyzer.tokenize(pattern);
        for (String term : queryTerms) {
            termSearchers.add(new BitapSearch(term, options.location, options.threshold, options.distance,
                options.includeMatches, options.findAllMatches, options.minMatchCharLength, options.isCaseSensitive,
                options.ignoreDiacritics, true));
            int docFreq = inverted.df.getOrDefault(term, 0);
            idfWeights.add(JsMath.log(1 + (inverted.fieldCount - docFreq + 0.5) / (docFreq + 0.5)));
        }
        combineAll = options.tokenMatchAll;
        numTerms = termSearchers.size();
        useMask = numTerms <= 31;
    }

    @Override
    public SearchResult searchIn(String text) {
        if (termSearchers.isEmpty()) {
            return SearchResult.noMatch();
        }
        List<int[]> allIndices = new ArrayList<>();
        double weightedScore = 0;
        double maxPossibleScore = 0;
        int matchedCount = 0;
        int matchedMask = 0;
        Set<Integer> matchedTerms = combineAll && !useMask ? new HashSet<>() : null;
        for (int i = 0; i < termSearchers.size(); i++) {
            SearchResult result = termSearchers.get(i).searchIn(text);
            double idf = idfWeights.get(i);
            maxPossibleScore += idf;
            if (result.isMatch) {
                matchedCount++;
                weightedScore += idf * (1 - result.score);
                if (result.indices != null) {
                    allIndices.addAll(result.indices);
                }
                if (combineAll) {
                    if (useMask) {
                        matchedMask |= 1 << i;
                    } else {
                        matchedTerms.add(i);
                    }
                }
            }
        }
        if (matchedCount == 0) {
            return SearchResult.noMatch();
        }
        double normalized = maxPossibleScore > 0 ? 1 - weightedScore / maxPossibleScore : 0;
        SearchResult out = new SearchResult(true, Math.max(0.001, normalized));
        if (options.includeMatches && !allIndices.isEmpty()) {
            out.indices = BitapSearch.mergeIndices(allIndices);
        }
        if (combineAll) {
            if (useMask) {
                out.matchedMask = matchedMask;
            } else {
                out.matchedTerms = matchedTerms;
            }
            out.termCount = numTerms;
        }
        return out;
    }
}
