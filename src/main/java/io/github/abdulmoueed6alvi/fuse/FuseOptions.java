package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The options of a {@link Fuse}, with the same names and defaults as in
 * Fuse.js. Make them with {@link #builder()}, or read the options object of a
 * Fuse.js configuration with {@link #fromMap(Map)}.
 *
 * <pre>{@code
 * FuseOptions options = FuseOptions.builder()
 *     .keys("title", "author.name")
 *     .threshold(0.4)
 *     .includeMatches(true)
 *     .build();
 * }</pre>
 */
public final class FuseOptions {
    /** The defaults, as Fuse.config has them. */
    public static final FuseOptions DEFAULTS = builder().build();

    final boolean isCaseSensitive;
    final boolean ignoreDiacritics;
    final boolean includeScore;
    final List<Object> keys;
    final boolean shouldSort;
    final Comparator<FuseCandidate> sortFn;
    final boolean includeMatches;
    final boolean findAllMatches;
    final int minMatchCharLength;
    final int location;
    final double threshold;
    final double distance;
    final boolean useExtendedSearch;
    final boolean useTokenSearch;
    final Function<String, List<String>> tokenize;
    final boolean tokenMatchAll;
    final BiFunction<Object, List<String>, ?> getFn;
    final boolean ignoreLocation;
    final boolean ignoreFieldNorm;
    final double fieldNormWeight;

    private FuseOptions(Builder b) {
        isCaseSensitive = b.isCaseSensitive;
        ignoreDiacritics = b.ignoreDiacritics;
        includeScore = b.includeScore;
        keys = Collections.unmodifiableList(new ArrayList<>(b.keys));
        shouldSort = b.shouldSort;
        sortFn = b.sortFn;
        includeMatches = b.includeMatches;
        findAllMatches = b.findAllMatches;
        minMatchCharLength = b.minMatchCharLength;
        location = b.location;
        threshold = b.threshold;
        distance = b.distance;
        useExtendedSearch = b.useExtendedSearch;
        useTokenSearch = b.useTokenSearch;
        tokenize = b.tokenize;
        tokenMatchAll = b.tokenMatchAll;
        getFn = b.getFn;
        ignoreLocation = b.ignoreLocation;
        ignoreFieldNorm = b.ignoreFieldNorm;
        fieldNormWeight = b.fieldNormWeight;
    }

    /**
     * A builder with Fuse.js's defaults.
     *
     * @return the builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * A builder that starts from these options.
     *
     * @return the builder
     */
    public Builder toBuilder() {
        Builder b = new Builder();
        b.isCaseSensitive = isCaseSensitive;
        b.ignoreDiacritics = ignoreDiacritics;
        b.includeScore = includeScore;
        b.keys = new ArrayList<>(keys);
        b.shouldSort = shouldSort;
        b.sortFn = sortFn;
        b.includeMatches = includeMatches;
        b.findAllMatches = findAllMatches;
        b.minMatchCharLength = minMatchCharLength;
        b.location = location;
        b.threshold = threshold;
        b.distance = distance;
        b.useExtendedSearch = useExtendedSearch;
        b.useTokenSearch = useTokenSearch;
        b.tokenize = tokenize;
        b.tokenMatchAll = tokenMatchAll;
        b.getFn = getFn;
        b.ignoreLocation = ignoreLocation;
        b.ignoreFieldNorm = ignoreFieldNorm;
        b.fieldNormWeight = fieldNormWeight;
        return b;
    }

    /**
     * Reads a Fuse.js options object, for instance one parsed from JSON:
     * {@code {"keys": ["title", {"name": "author.name", "weight": 2}],
     * "threshold": 0.3}}. Options that need a function (getFn, sortFn,
     * tokenize) are set on the builder instead; unknown names are ignored.
     *
     * @param options the options object
     * @return the options
     */
    public static FuseOptions fromMap(Map<String, ?> options) {
        Builder b = builder();
        for (Map.Entry<String, ?> e : options.entrySet()) {
            Object v = e.getValue();
            if (v == null) {
                continue;
            }
            switch (e.getKey()) {
                case "isCaseSensitive": b.isCaseSensitive(Js.truthy(v)); break;
                case "ignoreDiacritics": b.ignoreDiacritics(Js.truthy(v)); break;
                case "includeScore": b.includeScore(Js.truthy(v)); break;
                case "keys": b.keys(Js.items(v)); break;
                case "shouldSort": b.shouldSort(Js.truthy(v)); break;
                case "includeMatches": b.includeMatches(Js.truthy(v)); break;
                case "findAllMatches": b.findAllMatches(Js.truthy(v)); break;
                case "minMatchCharLength": b.minMatchCharLength(((Number) v).intValue()); break;
                case "location": b.location(((Number) v).intValue()); break;
                case "threshold": b.threshold(((Number) v).doubleValue()); break;
                case "distance": b.distance(((Number) v).doubleValue()); break;
                case "useExtendedSearch": b.useExtendedSearch(Js.truthy(v)); break;
                case "useTokenSearch": b.useTokenSearch(Js.truthy(v)); break;
                case "tokenMatch": b.tokenMatch(v.toString()); break;
                case "ignoreLocation": b.ignoreLocation(Js.truthy(v)); break;
                case "ignoreFieldNorm": b.ignoreFieldNorm(Js.truthy(v)); break;
                case "fieldNormWeight": b.fieldNormWeight(((Number) v).doubleValue()); break;
                case "sortFn":
                    if (v instanceof Comparator) {
                        @SuppressWarnings("unchecked")
                        Comparator<FuseCandidate> c = (Comparator<FuseCandidate>) v;
                        b.sortFn(c);
                    }
                    break;
                case "tokenize":
                    if (v instanceof Pattern) {
                        b.tokenize((Pattern) v);
                    } else if (v instanceof Function) {
                        @SuppressWarnings("unchecked")
                        Function<String, List<String>> f = (Function<String, List<String>>) v;
                        b.tokenize(f);
                    }
                    break;
                default:
                    break;
            }
        }
        return b.build();
    }

    /** @return whether case matters (default false) */
    public boolean isCaseSensitive() {
        return isCaseSensitive;
    }

    /** @return whether accents and other diacritics are ignored (default false) */
    public boolean ignoreDiacritics() {
        return ignoreDiacritics;
    }

    /** @return whether results carry their score (default false) */
    public boolean includeScore() {
        return includeScore;
    }

    /** @return the keys to search in, as given */
    public List<Object> keys() {
        return keys;
    }

    /** @return whether results are sorted by score (default true) */
    public boolean shouldSort() {
        return shouldSort;
    }

    /** @return whether results carry the matched ranges (default false) */
    public boolean includeMatches() {
        return includeMatches;
    }

    /** @return whether the search goes on after a perfect match (default false) */
    public boolean findAllMatches() {
        return findAllMatches;
    }

    /** @return the shortest match length that counts (default 1) */
    public int minMatchCharLength() {
        return minMatchCharLength;
    }

    /** @return where in the text the pattern is expected (default 0) */
    public int location() {
        return location;
    }

    /** @return the score above which a match is dropped: 0 is exact, 1 matches anything (default 0.6) */
    public double threshold() {
        return threshold;
    }

    /** @return how far from the location a match may be, as a share of the threshold (default 100) */
    public double distance() {
        return distance;
    }

    /** @return whether extended search syntax is on (default false) */
    public boolean useExtendedSearch() {
        return useExtendedSearch;
    }

    /** @return whether token search is on (default false) */
    public boolean useTokenSearch() {
        return useTokenSearch;
    }

    /** @return "any" or "all": how many query words token search needs (default "any") */
    public String tokenMatch() {
        return tokenMatchAll ? "all" : "any";
    }

    /** @return whether the location is ignored (default false) */
    public boolean ignoreLocation() {
        return ignoreLocation;
    }

    /** @return whether field length is left out of scores (default false) */
    public boolean ignoreFieldNorm() {
        return ignoreFieldNorm;
    }

    /** @return how much field length counts in scores (default 1) */
    public double fieldNormWeight() {
        return fieldNormWeight;
    }

    /** Builds {@link FuseOptions}; every setter returns the builder. */
    public static final class Builder {
        private boolean isCaseSensitive;
        private boolean ignoreDiacritics;
        private boolean includeScore;
        private List<Object> keys = new ArrayList<>();
        private boolean shouldSort = true;
        private Comparator<FuseCandidate> sortFn;
        private boolean includeMatches;
        private boolean findAllMatches;
        private int minMatchCharLength = 1;
        private int location;
        private double threshold = 0.6;
        private double distance = 100;
        private boolean useExtendedSearch;
        private boolean useTokenSearch;
        private Function<String, List<String>> tokenize;
        private boolean tokenMatchAll;
        private BiFunction<Object, List<String>, ?> getFn = Fuse::get;
        private boolean ignoreLocation;
        private boolean ignoreFieldNorm;
        private double fieldNormWeight = 1;

        private Builder() {
        }

        /**
         * Whether case matters.
         *
         * @param v true to match case
         * @return this builder
         */
        public Builder isCaseSensitive(boolean v) {
            isCaseSensitive = v;
            return this;
        }

        /**
         * Whether to ignore diacritics, so "cafe" finds "café".
         *
         * @param v true to ignore them
         * @return this builder
         */
        public Builder ignoreDiacritics(boolean v) {
            ignoreDiacritics = v;
            return this;
        }

        /**
         * Whether results carry their score: 0 is a perfect match, 1 no match.
         *
         * @param v true to include scores
         * @return this builder
         */
        public Builder includeScore(boolean v) {
            includeScore = v;
            return this;
        }

        /**
         * The keys to search in, for lists of objects: strings ("title",
         * "author.name"), lists of property names, {@link FuseKey}s, or maps
         * like {@code {name, weight}}.
         *
         * @param keys the keys
         * @return this builder
         */
        public Builder keys(Object... keys) {
            return keys(Arrays.asList(keys));
        }

        /**
         * The keys to search in.
         *
         * @param keys the keys
         * @return this builder
         */
        public Builder keys(List<?> keys) {
            this.keys = new ArrayList<>(Objects.requireNonNull(keys, "keys"));
            return this;
        }

        /**
         * Whether to sort results by score.
         *
         * @param v false to keep the list's order
         * @return this builder
         */
        public Builder shouldSort(boolean v) {
            shouldSort = v;
            return this;
        }

        /**
         * How to sort results; the default sorts by score, then by position in the list.
         *
         * @param sortFn the order, or null for the default
         * @return this builder
         */
        public Builder sortFn(Comparator<FuseCandidate> sortFn) {
            this.sortFn = sortFn;
            return this;
        }

        /**
         * Whether results carry the ranges that matched, for highlighting.
         *
         * @param v true to include matches
         * @return this builder
         */
        public Builder includeMatches(boolean v) {
            includeMatches = v;
            return this;
        }

        /**
         * Whether to keep searching after a perfect match, so every match is highlighted.
         *
         * @param v true to find them all
         * @return this builder
         */
        public Builder findAllMatches(boolean v) {
            findAllMatches = v;
            return this;
        }

        /**
         * The shortest match length that counts.
         *
         * @param v the length
         * @return this builder
         */
        public Builder minMatchCharLength(int v) {
            minMatchCharLength = v;
            return this;
        }

        /**
         * Where in the text the pattern is expected to be.
         *
         * @param v the position
         * @return this builder
         */
        public Builder location(int v) {
            location = v;
            return this;
        }

        /**
         * The score above which a match is dropped: 0 needs a perfect match, 1 matches anything.
         *
         * @param v the threshold
         * @return this builder
         */
        public Builder threshold(double v) {
            threshold = v;
            return this;
        }

        /**
         * How far from the location a match may be: a match at distance
         * characters away scores 1 more than one at the location.
         *
         * @param v the distance
         * @return this builder
         */
        public Builder distance(double v) {
            distance = v;
            return this;
        }

        /**
         * Whether to read extended search syntax: {@code =exact 'include ^prefix suffix$ !not}, and | between alternatives.
         *
         * @param v true to use it
         * @return this builder
         */
        public Builder useExtendedSearch(boolean v) {
            useExtendedSearch = v;
            return this;
        }

        /**
         * Whether to search each word on its own, weighted by how rare it is.
         *
         * @param v true to use token search
         * @return this builder
         */
        public Builder useTokenSearch(boolean v) {
            useTokenSearch = v;
            return this;
        }

        /**
         * How token search splits text; the default keeps runs of letters, marks, digits and underscores.
         *
         * @param tokenize splits lower-cased text into words, or null for the default
         * @return this builder
         */
        public Builder tokenize(Function<String, List<String>> tokenize) {
            this.tokenize = tokenize;
            return this;
        }

        /**
         * How token search splits text: every match of this pattern is a word.
         *
         * @param pattern the pattern of a word
         * @return this builder
         */
        public Builder tokenize(Pattern pattern) {
            Objects.requireNonNull(pattern, "pattern");
            this.tokenize = text -> {
                List<String> out = new ArrayList<>();
                Matcher m = pattern.matcher(text);
                while (m.find()) {
                    out.add(m.group());
                }
                return out;
            };
            return this;
        }

        /**
         * Whether token search needs every word of the query ("all") or any of them ("any", the default).
         *
         * @param v "all" or "any"
         * @return this builder
         */
        public Builder tokenMatch(String v) {
            tokenMatchAll = "all".equals(v);
            return this;
        }

        /**
         * How to read a key's value from a document; the default is {@link Fuse#get(Object, List)}.
         *
         * @param getFn takes the document and the key's path
         * @return this builder
         */
        public Builder getFn(BiFunction<Object, List<String>, ?> getFn) {
            this.getFn = Objects.requireNonNull(getFn, "getFn");
            return this;
        }

        /**
         * Whether to ignore where in the text a match is.
         *
         * @param v true to ignore the location
         * @return this builder
         */
        public Builder ignoreLocation(boolean v) {
            ignoreLocation = v;
            return this;
        }

        /**
         * Whether to leave field length out of scores.
         *
         * @param v true to ignore it
         * @return this builder
         */
        public Builder ignoreFieldNorm(boolean v) {
            ignoreFieldNorm = v;
            return this;
        }

        /**
         * How much field length counts: 0 not at all, 1 the default, higher more.
         *
         * @param v the weight
         * @return this builder
         */
        public Builder fieldNormWeight(double v) {
            fieldNormWeight = v;
            return this;
        }

        /**
         * Makes the options.
         *
         * @return the options
         */
        public FuseOptions build() {
            return new FuseOptions(this);
        }
    }
}
