package io.github.abdulmoueed6alvi.fuse;

/** Finds a pattern in a text: Fuse.js's BitapSearch, ExtendedSearch and TokenSearch. */
interface Searcher {
    SearchResult searchIn(String text);

    /** Fuse.js's createSearcher: extended search first, then token search, else fuzzy. */
    static Searcher create(String pattern, FuseOptions options, InvertedIndex invertedIndex) {
        if (options.useExtendedSearch) {
            return new ExtendedSearch(pattern, options);
        }
        if (options.useTokenSearch) {
            if (invertedIndex == null) {
                // Fuse.js fails here with a TypeError (no corpus statistics to weigh terms by).
                throw new IllegalStateException("Token search needs the statistics of a whole collection: use it through Fuse.search with a string query");
            }
            return new TokenSearch(pattern, options, invertedIndex);
        }
        return new BitapSearch(pattern, options.location, options.threshold, options.distance, options.includeMatches,
            options.findAllMatches, options.minMatchCharLength, options.isCaseSensitive, options.ignoreDiacritics,
            options.ignoreLocation);
    }
}
