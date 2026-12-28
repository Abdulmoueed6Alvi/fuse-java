package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Fuzzy search, a port of Fuse.js 7.5.0: the same options, the same results
 * in the same order, the same scores and match ranges, and the same index
 * format.
 *
 * <pre>{@code
 * Fuse<Book> fuse = new Fuse<>(books, FuseOptions.builder()
 *     .keys("title", "author.name")
 *     .includeScore(true)
 *     .build());
 * for (FuseResult<Book> r : fuse.search("old man war")) {
 *     System.out.println(r.item().title() + " " + r.score());
 * }
 * }</pre>
 *
 * Documents can be maps, records, beans or plain strings. A Fuse is not safe
 * for use by several threads at once while documents are added or removed;
 * searching alone from several threads is fine.
 *
 * @param <T> the type of the documents
 */
public final class Fuse<T> {
    /** The Fuse.js version whose behaviour this library follows. */
    public static final String VERSION = "7.5.0";

    static final String INCORRECT_INDEX_TYPE = "Incorrect 'index' type";
    static final String MATCH_TOKEN_SEARCH_UNSUPPORTED = "Fuse.match does not support useTokenSearch: token search requires corpus-level statistics (df, fieldCount) that a one-off string comparison does not have. Use new Fuse(...).search(...) instead.";

    private static final Comparator<FuseCandidate> DEFAULT_SORT = (a, b) -> a.score() == b.score()
        ? (a.refIndex() < b.refIndex() ? -1 : 1)
        : (a.score() < b.score() ? -1 : 1);

    private final FuseOptions options;
    private final KeyStore keyStore;
    private List<T> docs;
    private FuseIndex index;
    private InvertedIndex inverted;
    private String lastQuery;
    private Searcher lastSearcher;

    /**
     * A Fuse over a list of strings, with the default options.
     *
     * @param docs the documents
     */
    public Fuse(List<? extends T> docs) {
        this(docs, FuseOptions.DEFAULTS, null);
    }

    /**
     * A Fuse over these documents.
     *
     * @param docs the documents (copied; the list is not changed by {@link #add} and {@link #remove})
     * @param options the options
     */
    public Fuse(List<? extends T> docs, FuseOptions options) {
        this(docs, options, null);
    }

    /**
     * A Fuse over these documents with an index built earlier, here or in Fuse.js.
     *
     * @param docs the documents the index was built from
     * @param options the options
     * @param index the index, or null to build one
     */
    public Fuse(List<? extends T> docs, FuseOptions options, FuseIndex index) {
        this.options = Objects.requireNonNull(options, "options");
        this.keyStore = new KeyStore(options.keys);
        setCollection(docs, index);
    }

    /**
     * Fuse.createIndex(keys, docs).
     *
     * @param keys the keys
     * @param docs the documents
     * @return the index
     */
    public static FuseIndex createIndex(List<?> keys, List<?> docs) {
        return FuseIndex.create(keys, docs);
    }

    /**
     * Fuse.parseIndex(JSON.parse(json)).
     *
     * @param json an index saved by {@link FuseIndex#toJson()} or by Fuse.js
     * @return the index
     */
    public static FuseIndex parseIndex(String json) {
        return FuseIndex.parse(json);
    }

    /**
     * Fuse.match: searches one text without building a Fuse.
     *
     * @param pattern what to search for
     * @param text where to search
     * @return whether it matched, the score, and the ranges if includeMatches is set
     */
    public static MatchResult match(String pattern, String text) {
        return match(pattern, text, FuseOptions.DEFAULTS);
    }

    /**
     * Fuse.match with options (all but token search, which needs a whole collection).
     *
     * @param pattern what to search for
     * @param text where to search
     * @param options the options
     * @return whether it matched, the score, and the ranges if includeMatches is set
     */
    public static MatchResult match(String pattern, String text, FuseOptions options) {
        if (options.useTokenSearch) {
            throw new FuseException(MATCH_TOKEN_SEARCH_UNSUPPORTED);
        }
        return new MatchResult(Searcher.create(pattern, options, null).searchIn(text));
    }

    /**
     * Fuse.js's default getter: reads a path from a document, through maps,
     * records, beans and public fields, and through every element of a list
     * on the way. A string, number or boolean at the end is returned as text;
     * values found through lists come back as a list.
     *
     * @param obj the document
     * @param path the property names
     * @return the text, a list of values, or null
     */
    public static Object get(Object obj, List<String> path) {
        List<Object> list = new ArrayList<>();
        boolean[] arr = {false};
        deepGet(obj, path, 0, null, list, arr);
        return arr[0] ? list : (list.isEmpty() ? null : list.get(0));
    }

    private static void deepGet(Object obj, List<String> path, int index, Integer arrayIndex, List<Object> list, boolean[] arr) {
        if (obj == null) {
            return;
        }
        String part = index < path.size() ? path.get(index) : null;
        if (part == null || part.isEmpty()) {
            list.add(arrayIndex != null ? new Js.Indexed(obj, arrayIndex) : obj);
            return;
        }
        Object value = Js.prop(obj, part);
        if (value == null) {
            return;
        }
        if (index == path.size() - 1 && Js.isPrimitive(value)) {
            String text = Js.toString(value);
            list.add(arrayIndex != null ? new Js.Indexed(text, arrayIndex) : text);
        } else if (Js.isArray(value)) {
            arr[0] = true;
            List<Object> items = Js.items(value);
            for (int i = 0; i < items.size(); i++) {
                deepGet(items.get(i), path, index + 1, i, list, arr);
            }
        } else {
            deepGet(value, path, index + 1, arrayIndex, list, arr);
        }
    }

    /**
     * Replaces the documents, and the index with them.
     *
     * @param docs the new documents
     * @param index their index, or null to build one
     */
    public void setCollection(List<? extends T> docs, FuseIndex index) {
        this.docs = new ArrayList<>(Objects.requireNonNull(docs, "docs"));
        this.index = index != null ? index : FuseIndex.create(options.keys, this.docs, options);
        if (options.useTokenSearch) {
            inverted = InvertedIndex.build(this.index.records, this.index.keys.size(), new Analyzer(options));
        } else {
            inverted = null;
        }
        invalidate();
    }

    /**
     * Adds a document at the end of the list.
     *
     * @param doc the document; null is ignored
     */
    public void add(T doc) {
        if (doc == null) {
            return;
        }
        docs.add(doc);
        FuseIndex.Record record = index.add(doc, docs.size() - 1);
        if (inverted != null && record != null) {
            inverted.ingest(record, index.keys.size(), new Analyzer(options));
        }
        invalidate();
    }

    /**
     * Removes every document the predicate accepts.
     *
     * @param predicate gets each document and its position
     * @return the documents removed
     */
    public List<T> remove(BiPredicate<? super T, Integer> predicate) {
        List<T> results = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < docs.size(); i++) {
            if (predicate.test(docs.get(i), i)) {
                results.add(docs.get(i));
                indices.add(i);
            }
        }
        if (!indices.isEmpty()) {
            if (inverted != null) {
                inverted.removeAndShift(indices);
            }
            Set<Integer> remove = new HashSet<>(indices);
            List<T> kept = new ArrayList<>(docs.size() - indices.size());
            for (int i = 0; i < docs.size(); i++) {
                if (!remove.contains(i)) {
                    kept.add(docs.get(i));
                }
            }
            docs = kept;
            index.removeAll(indices);
            invalidate();
        }
        return results;
    }

    /**
     * Removes the document at a position.
     *
     * @param idx the position
     * @return the document removed
     * @throws FuseException if there is no document there
     */
    public T removeAt(int idx) {
        if (idx < 0 || idx >= docs.size()) {
            throw new FuseException(FuseIndex.INVALID_DOC_INDEX);
        }
        if (inverted != null) {
            inverted.removeAndShift(InvertedIndex.list(idx));
        }
        T doc = docs.remove(idx);
        index.removeAt(idx);
        invalidate();
        return doc;
    }

    /**
     * The index, to save with {@link FuseIndex#toJson()}.
     *
     * @return the index
     */
    public FuseIndex getIndex() {
        return index;
    }

    /**
     * The documents, in order.
     *
     * @return a read-only view of the documents
     */
    public List<T> docs() {
        return Collections.unmodifiableList(docs);
    }

    /**
     * Searches for a pattern. With useExtendedSearch the pattern may use
     * operators ({@code =exact 'include ^prefix suffix$ !not}, | for or). An
     * empty pattern returns every document.
     *
     * @param query what to search for
     * @return the results, best first
     */
    public List<FuseResult<T>> search(String query) {
        return search((Object) query, -1);
    }

    /**
     * Searches for a pattern and returns at most limit results.
     *
     * @param query what to search for
     * @param limit the most results to return; negative for no limit
     * @return the results, best first
     */
    public List<FuseResult<T>> search(String query, int limit) {
        return search((Object) query, limit);
    }

    /**
     * Searches with a logical query: {@code {$and: [...]}}, {@code {$or:
     * [...]}}, {@code {key: pattern}} or {@code {$path: [...], $val: pattern}},
     * nested as deep as needed; see {@link FuseQuery}.
     *
     * @param query the query
     * @return the results, best first
     */
    public List<FuseResult<T>> search(Map<String, ?> query) {
        return search((Object) query, -1);
    }

    /**
     * Searches with a logical query and returns at most limit results.
     *
     * @param query the query
     * @param limit the most results to return; negative for no limit
     * @return the results, best first
     */
    public List<FuseResult<T>> search(Map<String, ?> query, int limit) {
        return search((Object) query, limit);
    }

    private List<FuseResult<T>> search(Object query, int limit) {
        Objects.requireNonNull(query, "query");
        boolean isString = query instanceof String;
        if (isString && Text.isBlank((String) query)) {
            List<FuseResult<T>> all = new ArrayList<>();
            for (int i = 0; i < docs.size() && (limit < 0 || i < limit); i++) {
                all.add(new FuseResult<>(docs.get(i), i, null, null));
            }
            return all;
        }
        Comparator<FuseCandidate> comparator = options.sortFn != null ? options.sortFn : DEFAULT_SORT;
        Comparator<Hit> sort = (a, b) -> comparator.compare(a, b);
        Comparator<Hit> stable = (a, b) -> {
            int c = comparator.compare(a, b);
            return c != 0 ? c : Integer.compare(a.idx, b.idx);
        };
        boolean stringDocs = !docs.isEmpty() && Js.isString(docs.get(0));
        List<Hit> results;
        if (options.shouldSort && limit > 0 && isString) {
            MaxHeap heap = new MaxHeap(limit, stable);
            if (stringDocs) {
                searchStringList((String) query, heap);
            } else {
                searchObjectList((String) query, heap);
            }
            results = heap.extractSorted();
        } else {
            results = isString ? (stringDocs ? searchStringList((String) query, null) : searchObjectList((String) query, null))
                : searchLogical(query);
            for (Hit hit : results) {
                hit.score = computeScore(hit.matches);
            }
            if (options.shouldSort) {
                results = MaxHeap.sort(results, isString ? stable : sort);
            }
            if (limit > -1 && results.size() > limit) {
                results = results.subList(0, limit);
            }
        }
        List<FuseResult<T>> out = new ArrayList<>(results.size());
        for (Hit hit : results) {
            T item = hit.idx >= 0 && hit.idx < docs.size() ? docs.get(hit.idx) : null;
            out.add(new FuseResult<>(item, hit.idx, options.includeScore ? hit.score : null,
                options.includeMatches ? formatMatches(hit) : null));
        }
        return out;
    }

    private Searcher searcher(String query) {
        if (query.equals(lastQuery)) {
            return lastSearcher;
        }
        Searcher s = Searcher.create(query, options, inverted);
        lastQuery = query;
        lastSearcher = s;
        return s;
    }

    private void invalidate() {
        lastQuery = null;
        lastSearcher = null;
    }

    private List<Key> normalizedKeys() {
        List<Key> out = new ArrayList<>(index.keys.size());
        for (Key key : index.keys) {
            Key own = keyStore.get(key.id);
            out.add(own != null ? own : key);
        }
        return out;
    }

    private List<Hit> searchStringList(String query, MaxHeap heap) {
        Searcher searcher = searcher(query);
        boolean requireAllTokens = options.useTokenSearch && options.tokenMatchAll;
        List<Hit> results = heap == null ? new ArrayList<>() : null;
        for (FuseIndex.Record record : index.records) {
            if (record.fields != null || record.v == null) {
                continue;
            }
            SearchResult r = searcher.searchIn(record.v);
            if (r.isMatch) {
                Match match = new Match(r, null, record.v, null, record.n == null ? Double.NaN : record.n);
                List<Match> matches = new ArrayList<>(1);
                matches.add(match);
                if (!requireAllTokens || coversAllTokens(matches)) {
                    Hit hit = new Hit(record.i, matches, docAt(record.i));
                    if (heap != null) {
                        hit.score = computeScore(matches);
                        heap.insert(hit);
                    } else {
                        results.add(hit);
                    }
                }
            }
        }
        return results;
    }

    private List<Hit> searchObjectList(String query, MaxHeap heap) {
        Searcher searcher = searcher(query);
        boolean requireAllTokens = options.useTokenSearch && options.tokenMatchAll;
        List<Key> keys = normalizedKeys();
        List<Hit> results = heap == null ? new ArrayList<>() : null;
        for (FuseIndex.Record record : index.records) {
            if (record.fields == null) {
                continue;
            }
            List<Match> matches = new ArrayList<>();
            boolean anyKeyFailed = false;
            boolean hasInverse = false;
            for (int k = 0; k < keys.size(); k++) {
                List<Match> keyMatches = findMatches(keys.get(k), record.field(k), searcher);
                if (!keyMatches.isEmpty()) {
                    matches.addAll(keyMatches);
                    if (keyMatches.get(0).hasInverse) {
                        hasInverse = true;
                    }
                } else {
                    anyKeyFailed = true;
                }
            }
            if (hasInverse && anyKeyFailed) {
                continue;
            }
            if (!matches.isEmpty() && (!requireAllTokens || coversAllTokens(matches))) {
                Hit hit = new Hit(record.i, matches, docAt(record.i));
                if (heap != null) {
                    hit.score = computeScore(matches);
                    heap.insert(hit);
                } else {
                    results.add(hit);
                }
            }
        }
        return results;
    }

    private List<Hit> searchLogical(Object query) {
        LogicalQuery.Node expression = LogicalQuery.parse(query, options);
        List<Key> keys = normalizedKeys();
        Map<Integer, Hit> byIdx = new LinkedHashMap<>();
        List<Hit> results = new ArrayList<>();
        for (FuseIndex.Record record : index.records) {
            if (record.fields == null) {
                continue;
            }
            List<List<Match>> expResults = evaluate(expression, record, keys);
            if (!expResults.isEmpty()) {
                Hit hit = byIdx.get(record.i);
                if (hit == null) {
                    hit = new Hit(record.i, new ArrayList<>(), docAt(record.i));
                    byIdx.put(record.i, hit);
                    results.add(hit);
                }
                for (List<Match> m : expResults) {
                    hit.matches.addAll(m);
                }
            }
        }
        return results;
    }

    private List<List<Match>> evaluate(LogicalQuery.Node node, FuseIndex.Record record, List<Key> keys) {
        if (node.isLeaf()) {
            List<Match> matches;
            if (node.keyId == null) {
                matches = new ArrayList<>();
                for (int k = 0; k < keys.size(); k++) {
                    matches.addAll(findMatches(keys.get(k), record.field(k), node.searcher));
                }
            } else {
                matches = findMatches(keyStore.get(node.keyId), index.valueForKeyId(record, node.keyId), node.searcher);
            }
            if (!matches.isEmpty()) {
                List<List<Match>> one = new ArrayList<>(1);
                one.add(matches);
                return one;
            }
            return Collections.emptyList();
        }
        List<List<Match>> res = new ArrayList<>();
        for (LogicalQuery.Node child : node.children) {
            List<List<Match>> result = evaluate(child, record, keys);
            if (!result.isEmpty()) {
                res.addAll(result);
            } else if (LogicalQuery.AND.equals(node.operator)) {
                return Collections.emptyList();
            }
        }
        return res;
    }

    private List<Match> findMatches(Key key, Object value, Searcher searcher) {
        if (value == null) {
            return Collections.emptyList();
        }
        List<Match> matches = new ArrayList<>();
        if (value instanceof List) {
            for (Object o : (List<?>) value) {
                FuseIndex.Sub sub = (FuseIndex.Sub) o;
                if (sub.v == null) {
                    continue;
                }
                SearchResult r = searcher.searchIn(sub.v);
                if (r.isMatch) {
                    matches.add(new Match(r, key, sub.v, sub.i, sub.norm()));
                }
            }
        } else {
            FuseIndex.Sub sub = (FuseIndex.Sub) value;
            if (sub.v == null) {
                throw new IllegalStateException("A value in the index has no text");
            }
            SearchResult r = searcher.searchIn(sub.v);
            if (r.isMatch) {
                matches.add(new Match(r, key, sub.v, null, sub.norm()));
            }
        }
        return matches;
    }

    private boolean coversAllTokens(List<Match> matches) {
        Integer termCount = matches.isEmpty() ? null : matches.get(0).termCount;
        if (termCount == null) {
            return true;
        }
        if (termCount <= 31) {
            int coverage = 0;
            for (Match m : matches) {
                coverage |= m.matchedMask == null ? 0 : m.matchedMask;
            }
            return coverage == (int) ((1L << termCount) - 1);
        }
        Set<Integer> coverage = new HashSet<>();
        for (Match m : matches) {
            if (m.matchedTerms != null) {
                coverage.addAll(m.matchedTerms);
            }
        }
        return coverage.size() == termCount;
    }

    private double computeScore(List<Match> matches) {
        double total = 1;
        for (Match m : matches) {
            double weight = m.key != null ? m.key.weight : Double.NaN;
            boolean hasWeight = weight != 0 && !Double.isNaN(weight);
            double base = m.score == 0 && hasWeight ? Math.ulp(1.0) : m.score;
            total *= JsMath.pow(base, (hasWeight ? weight : 1) * (options.ignoreFieldNorm ? 1 : m.norm));
        }
        return total;
    }

    private static List<FuseMatch> formatMatches(Hit hit) {
        List<FuseMatch> out = new ArrayList<>();
        for (Match m : hit.matches) {
            if (m.indices == null || m.indices.isEmpty()) {
                continue;
            }
            out.add(new FuseMatch(m.indices, m.value, m.key == null ? null : m.key.id,
                m.idx != null && m.idx > -1 ? m.idx : null));
        }
        return out;
    }

    private Object docAt(int idx) {
        return idx >= 0 && idx < docs.size() ? docs.get(idx) : null;
    }

    /** A match in one value: Fuse.js's {score, key, value, idx, norm, indices, ...}. */
    static final class Match {
        final double score;
        final Key key;
        final String value;
        final Integer idx;
        final double norm;
        final List<int[]> indices;
        final boolean hasInverse;
        final Integer matchedMask;
        final Set<Integer> matchedTerms;
        final Integer termCount;

        Match(SearchResult r, Key key, String value, Integer idx, double norm) {
            this.score = r.score;
            this.key = key;
            this.value = value;
            this.idx = idx;
            this.norm = norm;
            this.indices = r.indices;
            this.hasInverse = r.hasInverse;
            this.matchedMask = r.matchedMask;
            this.matchedTerms = r.matchedTerms;
            this.termCount = r.termCount;
        }
    }

    /** A document that matched: Fuse.js's {idx, item, matches, score}. */
    static final class Hit implements FuseCandidate {
        final int idx;
        final List<Match> matches;
        final Object doc;
        double score;

        Hit(int idx, List<Match> matches, Object doc) {
            this.idx = idx;
            this.matches = matches;
            this.doc = doc;
        }

        @Override
        public int refIndex() {
            return idx;
        }

        @Override
        public double score() {
            return score;
        }

        @Override
        public Object item() {
            return doc;
        }
    }

    /** The best limit results so far, worst on top (Fuse.js's MaxHeap). */
    static final class MaxHeap {
        private final int limit;
        private final Comparator<Hit> comparator;
        private final List<Hit> heap = new ArrayList<>();

        MaxHeap(int limit, Comparator<Hit> comparator) {
            this.limit = limit;
            this.comparator = comparator;
        }

        void insert(Hit item) {
            if (heap.size() < limit) {
                heap.add(item);
                bubbleUp(heap.size() - 1);
            } else if (comparator.compare(item, heap.get(0)) < 0) {
                heap.set(0, item);
                sinkDown(0);
            }
        }

        List<Hit> extractSorted() {
            return sort(heap, comparator);
        }

        private void bubbleUp(int i) {
            while (i > 0) {
                int parent = (i - 1) >> 1;
                if (comparator.compare(heap.get(i), heap.get(parent)) <= 0) {
                    break;
                }
                Collections.swap(heap, i, parent);
                i = parent;
            }
        }

        private void sinkDown(int i) {
            int len = heap.size();
            int largest = i;
            do {
                i = largest;
                int left = 2 * i + 1;
                int right = 2 * i + 2;
                if (left < len && comparator.compare(heap.get(left), heap.get(largest)) > 0) {
                    largest = left;
                }
                if (right < len && comparator.compare(heap.get(right), heap.get(largest)) > 0) {
                    largest = right;
                }
                if (largest != i) {
                    Collections.swap(heap, i, largest);
                }
            } while (largest != i);
        }

        /** A stable merge sort that never rejects a comparator, as Array.prototype.sort does not. */
        static List<Hit> sort(List<Hit> items, Comparator<Hit> c) {
            Hit[] a = items.toArray(new Hit[0]);
            Hit[] tmp = new Hit[a.length];
            mergeSort(a, tmp, 0, a.length, c);
            List<Hit> out = new ArrayList<>(a.length);
            Collections.addAll(out, a);
            return out;
        }

        private static void mergeSort(Hit[] a, Hit[] tmp, int lo, int hi, Comparator<Hit> c) {
            if (hi - lo < 2) {
                return;
            }
            int mid = (lo + hi) >>> 1;
            mergeSort(a, tmp, lo, mid, c);
            mergeSort(a, tmp, mid, hi, c);
            if (c.compare(a[mid - 1], a[mid]) <= 0) {
                return;
            }
            System.arraycopy(a, lo, tmp, lo, hi - lo);
            int i = lo;
            int j = mid;
            for (int k = lo; k < hi; k++) {
                if (i < mid && (j >= hi || c.compare(tmp[j], tmp[i]) >= 0)) {
                    a[k] = tmp[i++];
                } else {
                    a[k] = tmp[j++];
                }
            }
        }
    }
}
