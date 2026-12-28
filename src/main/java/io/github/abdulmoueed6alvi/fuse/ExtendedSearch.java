package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fuse.js's extended search: space-separated terms that must all match, with
 * {@code |} between alternatives, and these operators:
 * {@code =exact}, {@code 'include}, {@code ^prefix}, {@code suffix$},
 * {@code !not-include}, {@code !^not-prefix}, {@code !not-suffix$}; plain
 * terms are fuzzy. Quotes keep spaces in a term ({@code ="old man"}).
 */
final class ExtendedSearch implements Searcher {
    // JavaScript's . (anything but a line terminator) and $ (the very end).
    private static final String ANY = "([^\\n\\r\\u2028\\u2029]*)";
    private static final String END = "\\z";

    private enum Type {
        EXACT("exact", "^=\"" + ANY + "\"" + END, "^=" + ANY + END),
        INCLUDE("include", "^'\"" + ANY + "\"" + END, "^'" + ANY + END),
        PREFIX_EXACT("prefix-exact", "^\\^\"" + ANY + "\"" + END, "^\\^" + ANY + END),
        INVERSE_PREFIX_EXACT("inverse-prefix-exact", "^!\\^\"" + ANY + "\"" + END, "^!\\^" + ANY + END),
        INVERSE_SUFFIX_EXACT("inverse-suffix-exact", "^!\"" + ANY + "\"\\$" + END, "^!" + ANY + "\\$" + END),
        SUFFIX_EXACT("suffix-exact", "^\"" + ANY + "\"\\$" + END, "^" + ANY + "\\$" + END),
        INVERSE_EXACT("inverse-exact", "^!\"" + ANY + "\"" + END, "^!" + ANY + END),
        FUZZY("fuzzy", "^\"" + ANY + "\"" + END, "^" + ANY + END);

        final String label;
        final Pattern multi;
        final Pattern single;

        Type(String label, String multi, String single) {
            this.label = label;
            this.multi = Pattern.compile(multi);
            this.single = Pattern.compile(single);
        }

        boolean inverse() {
            return label.startsWith("inverse");
        }

        /** Whether its indices are a list of ranges (fuzzy, include) rather than one range. */
        boolean multiMatch() {
            return this == FUZZY || this == INCLUDE;
        }
    }

    private static final class Matcher1 {
        final Type type;
        final String pattern;
        final BitapSearch bitap;

        Matcher1(Type type, String pattern, FuseOptions o) {
            this.type = type;
            this.pattern = pattern;
            this.bitap = type == Type.FUZZY ? new BitapSearch(pattern, o.location, o.threshold, o.distance, o.includeMatches,
                o.findAllMatches, o.minMatchCharLength, o.isCaseSensitive, o.ignoreDiacritics, o.ignoreLocation) : null;
        }

        /** Returns the result; for single-range types the indices hold that one range. */
        SearchResult search(String text) {
            boolean isMatch;
            int[] range;
            switch (type) {
                case EXACT:
                    isMatch = text.equals(pattern);
                    range = new int[] {0, pattern.length() - 1};
                    break;
                case INCLUDE: {
                    int location = 0;
                    int index;
                    List<int[]> indices = new ArrayList<>();
                    int patternLen = pattern.length();
                    while ((index = text.indexOf(pattern, location)) > -1) {
                        location = index + patternLen;
                        indices.add(new int[] {index, location - 1});
                    }
                    SearchResult r = new SearchResult(!indices.isEmpty(), indices.isEmpty() ? 1 : 0);
                    r.indices = indices;
                    return r;
                }
                case PREFIX_EXACT:
                    isMatch = text.startsWith(pattern);
                    range = new int[] {0, pattern.length() - 1};
                    break;
                case INVERSE_PREFIX_EXACT:
                    isMatch = !text.startsWith(pattern);
                    range = new int[] {0, text.length() - 1};
                    break;
                case INVERSE_SUFFIX_EXACT:
                    isMatch = !text.endsWith(pattern);
                    range = new int[] {0, text.length() - 1};
                    break;
                case SUFFIX_EXACT:
                    isMatch = text.endsWith(pattern);
                    range = new int[] {text.length() - pattern.length(), text.length() - 1};
                    break;
                case INVERSE_EXACT:
                    isMatch = !text.contains(pattern);
                    range = new int[] {0, text.length() - 1};
                    break;
                default:
                    return bitap.searchIn(text);
            }
            SearchResult r = new SearchResult(isMatch, isMatch ? 0 : 1);
            List<int[]> one = new ArrayList<>(1);
            one.add(range);
            r.indices = one;
            return r;
        }
    }

    private final List<List<Matcher1>> query;
    private final boolean isCaseSensitive;
    private final boolean ignoreDiacritics;
    private final boolean includeMatches;

    ExtendedSearch(String pattern, FuseOptions options) {
        this.isCaseSensitive = options.isCaseSensitive;
        this.ignoreDiacritics = options.ignoreDiacritics;
        this.includeMatches = options.includeMatches;
        pattern = isCaseSensitive ? pattern : Text.toLowerCase(pattern);
        pattern = ignoreDiacritics ? Diacritics.strip(pattern) : pattern;
        this.query = parseQuery(pattern, options);
    }

    @Override
    public SearchResult searchIn(String text) {
        text = isCaseSensitive ? text : Text.toLowerCase(text);
        text = ignoreDiacritics ? Diacritics.strip(text) : text;
        for (List<Matcher1> searchers : query) {
            List<int[]> allIndices = new ArrayList<>();
            int numMatches = 0;
            double totalScore = 0;
            boolean hasInverse = false;
            for (Matcher1 matcher : searchers) {
                SearchResult r = matcher.search(text);
                if (r.isMatch) {
                    numMatches += 1;
                    totalScore += r.score;
                    if (matcher.type.inverse()) {
                        hasInverse = true;
                    }
                    if (includeMatches) {
                        if (matcher.type.multiMatch()) {
                            if (r.indices != null) {
                                allIndices.addAll(r.indices);
                            }
                        } else {
                            allIndices.add(r.indices.get(0));
                        }
                    }
                } else {
                    totalScore = 0;
                    numMatches = 0;
                    allIndices.clear();
                    hasInverse = false;
                    break;
                }
            }
            if (numMatches != 0) {
                SearchResult result = new SearchResult(true, totalScore / numMatches);
                if (hasInverse) {
                    result.hasInverse = true;
                }
                if (includeMatches) {
                    result.indices = BitapSearch.mergeIndices(allIndices);
                }
                return result;
            }
        }
        return SearchResult.noMatch();
    }

    /** Fuse.js's parseQuery: alternatives split on |, each a list of term matchers. */
    static List<List<Matcher1>> parseQuery(String pattern, FuseOptions options) {
        List<List<Matcher1>> out = new ArrayList<>();
        String escaped = pattern.replace("\\|", "\u0000");
        for (String item : split(escaped)) {
            List<Matcher1> results = new ArrayList<>();
            for (String queryItem : tokenize(Text.trim(item.replace('\u0000', '|')))) {
                if (queryItem.isEmpty() || Text.trim(queryItem).isEmpty()) {
                    continue;
                }
                Matcher1 found = null;
                for (Type type : Type.values()) {
                    String token = match(queryItem, type.multi);
                    if (token != null && !token.isEmpty()) {
                        found = new Matcher1(type, token, options);
                        break;
                    }
                }
                if (found == null) {
                    for (Type type : Type.values()) {
                        String token = match(queryItem, type.single);
                        if (token != null && !token.isEmpty()) {
                            found = new Matcher1(type, token, options);
                            break;
                        }
                    }
                }
                if (found != null) {
                    results.add(found);
                }
            }
            out.add(results);
        }
        return out;
    }

    // String.prototype.split("|"), which keeps empty parts.
    private static List<String> split(String s) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '|') {
                parts.add(s.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(s.substring(start));
        return parts;
    }

    private static String match(String text, Pattern p) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    /** Fuse.js's tokenizer: splits on spaces, but a quoted term runs to its closing quote. */
    static List<String> tokenize(String pattern) {
        List<String> tokens = new ArrayList<>();
        int len = pattern.length();
        int i = 0;
        while (i < len) {
            while (i < len && pattern.charAt(i) == ' ') {
                i++;
            }
            if (i >= len) {
                break;
            }
            int j = i;
            while (j < len && pattern.charAt(j) != ' ' && pattern.charAt(j) != '"') {
                j++;
            }
            if (j < len && pattern.charAt(j) == '"') {
                j++;
                while (j < len) {
                    if (pattern.charAt(j) == '"') {
                        int next = j + 1;
                        if (next >= len || pattern.charAt(next) == ' ') {
                            j++;
                            break;
                        }
                        if (pattern.charAt(next) == '$' && (next + 1 >= len || pattern.charAt(next + 1) == ' ')) {
                            j += 2;
                            break;
                        }
                    }
                    j++;
                }
                tokens.add(pattern.substring(i, j));
                i = j;
            } else {
                while (j < len && pattern.charAt(j) != ' ') {
                    j++;
                }
                tokens.add(pattern.substring(i, j));
                i = j;
            }
        }
        return tokens;
    }
}
