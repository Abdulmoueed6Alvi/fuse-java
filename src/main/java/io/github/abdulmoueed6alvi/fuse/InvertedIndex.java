package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Term statistics for token search: how many fields contain each term. */
final class InvertedIndex {
    int fieldCount;
    final Map<String, Integer> df = new HashMap<>();
    Map<Integer, Integer> docFieldCount = new LinkedHashMap<>();
    Map<Integer, Map<String, Integer>> docTermFieldHits = new LinkedHashMap<>();

    static InvertedIndex build(List<FuseIndex.Record> records, int keyCount, Analyzer analyzer) {
        InvertedIndex index = new InvertedIndex();
        for (FuseIndex.Record record : records) {
            index.ingest(record, keyCount, analyzer);
        }
        return index;
    }

    void ingest(FuseIndex.Record record, int keyCount, Analyzer analyzer) {
        if (record.fields == null) {
            if (record.v != null) {
                addField(record.v, record.i, analyzer);
            }
            return;
        }
        for (int k = 0; k < keyCount; k++) {
            Object value = record.field(k);
            if (value == null) {
                continue;
            }
            if (value instanceof List) {
                for (Object sub : (List<?>) value) {
                    addField(((FuseIndex.Sub) sub).v, record.i, analyzer);
                }
            } else {
                addField(((FuseIndex.Sub) value).v, record.i, analyzer);
            }
        }
    }

    private void addField(String text, int docIdx, Analyzer analyzer) {
        List<String> tokens = analyzer.tokenize(text);
        if (tokens.isEmpty()) {
            return;
        }
        fieldCount++;
        docFieldCount.merge(docIdx, 1, Integer::sum);
        Map<String, Integer> perDoc = docTermFieldHits.computeIfAbsent(docIdx, d -> new LinkedHashMap<>());
        for (String term : new LinkedHashSet<>(tokens)) {
            perDoc.merge(term, 1, Integer::sum);
            df.merge(term, 1, Integer::sum);
        }
    }

    private void remove(int docIdx) {
        Integer count = docFieldCount.get(docIdx);
        if (count == null) {
            return;
        }
        fieldCount -= count;
        docFieldCount.remove(docIdx);
        Map<String, Integer> perDoc = docTermFieldHits.get(docIdx);
        if (perDoc == null) {
            return;
        }
        for (Map.Entry<String, Integer> e : perDoc.entrySet()) {
            int next = df.getOrDefault(e.getKey(), 0) - e.getValue();
            if (next <= 0) {
                df.remove(e.getKey());
            } else {
                df.put(e.getKey(), next);
            }
        }
        docTermFieldHits.remove(docIdx);
    }

    /** Removes these documents and moves the later ones down, as their positions in the list change. */
    void removeAndShift(List<Integer> removed) {
        if (removed.isEmpty()) {
            return;
        }
        TreeSet<Integer> set = new TreeSet<>(removed);
        int[] sorted = new int[set.size()];
        int k = 0;
        for (int v : set) {
            sorted[k++] = v;
            remove(v);
        }
        int firstRemoved = sorted[0];
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> e : docFieldCount.entrySet()) {
            int old = e.getKey();
            counts.put(old > firstRemoved ? shift(sorted, old) : old, e.getValue());
        }
        docFieldCount = counts;
        Map<Integer, Map<String, Integer>> hits = new LinkedHashMap<>();
        for (Map.Entry<Integer, Map<String, Integer>> e : docTermFieldHits.entrySet()) {
            int old = e.getKey();
            hits.put(old > firstRemoved ? shift(sorted, old) : old, e.getValue());
        }
        docTermFieldHits = hits;
    }

    private static int shift(int[] sorted, int oldIdx) {
        int lo = 0;
        int hi = sorted.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted[mid] < oldIdx) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return oldIdx - lo;
    }

    static List<Integer> list(int idx) {
        List<Integer> out = new ArrayList<>(1);
        out.add(idx);
        return out;
    }
}
