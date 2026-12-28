package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiFunction;

/**
 * A Fuse index: the text of every document, with each value's field norm.
 * Build one ahead of time with {@link #create(List, List)}, save it with
 * {@link #toJson()} and load it with {@link #parse(String)}, here or in
 * Fuse.js: the JSON is the same as {@code JSON.stringify(Fuse.createIndex(keys,
 * docs))}, and {@code Fuse.parseIndex(JSON.parse(json))} loads what this
 * class writes.
 */
public final class FuseIndex {
    static final String INVALID_DOC_INDEX = "Invalid doc index: must be a non-negative integer within the bounds of the docs array";

    /** One value of a key: {v, i, n}. */
    static final class Sub {
        final String v;
        final Integer i;
        final Double n;

        Sub(String v, Integer i, Double n) {
            this.v = v;
            this.i = i;
            this.n = n;
        }

        double norm() {
            return n == null ? Double.NaN : n;
        }

        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("v", v);
            if (i != null) {
                m.put("i", i);
            }
            if (n != null) {
                m.put("n", n);
            }
            return m;
        }
    }

    /** A document: {v, i, n} for a string, {i, $} for an object. */
    static final class Record {
        int i;
        final String v;
        final Double n;
        /** For an object: key index to a Sub or a List of Subs; null for a string. */
        final Object[] fields;

        Record(int i, String v, Double n, Object[] fields) {
            this.i = i;
            this.v = v;
            this.n = n;
            this.fields = fields;
        }

        Object field(int keyIndex) {
            return fields != null && keyIndex >= 0 && keyIndex < fields.length ? fields[keyIndex] : null;
        }

        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            if (fields == null) {
                m.put("v", v);
                m.put("i", i);
                if (n != null) {
                    m.put("n", n);
                }
                return m;
            }
            m.put("i", i);
            Map<String, Object> f = new LinkedHashMap<>();
            for (int k = 0; k < fields.length; k++) {
                Object value = fields[k];
                if (value instanceof Sub) {
                    f.put(Integer.toString(k), ((Sub) value).toMap());
                } else if (value != null) {
                    List<Object> subs = new ArrayList<>();
                    for (Object s : (List<?>) value) {
                        subs.add(((Sub) s).toMap());
                    }
                    f.put(Integer.toString(k), subs);
                }
            }
            m.put("$", f);
            return m;
        }
    }

    /** Field norms: 1 / sqrt(number of words) to the power of the weight, rounded to 3 places. */
    static final class Norm {
        private final double weight;
        private final Map<Integer, Double> cache = new HashMap<>();

        Norm(double weight) {
            this.weight = weight;
        }

        double get(String value) {
            int numTokens = 0;
            boolean inWord = false;
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (!((c >= 9 && c <= 13) || c == 32 || c == 160)) {
                    if (!inWord) {
                        numTokens++;
                        inWord = true;
                    }
                } else {
                    inWord = false;
                }
            }
            if (numTokens == 0) {
                numTokens = 1;
            }
            Double cached = cache.get(numTokens);
            if (cached != null) {
                return cached;
            }
            double n = JsMath.round(1000 / JsMath.pow(numTokens, 0.5 * weight)) / 1000;
            cache.put(numTokens, n);
            return n;
        }

        void clear() {
            cache.clear();
        }
    }

    final Norm norm;
    final BiFunction<Object, List<String>, ?> getFn;
    private boolean isCreated;
    private List<?> docs = Collections.emptyList();
    List<Key> keys = new ArrayList<>();
    private Map<String, Integer> keysMap = new HashMap<>();
    List<Record> records = new ArrayList<>();

    FuseIndex(BiFunction<Object, List<String>, ?> getFn, double fieldNormWeight) {
        this.norm = new Norm(fieldNormWeight);
        this.getFn = getFn;
    }

    /**
     * Fuse.createIndex(keys, docs): builds the index that a Fuse with these
     * keys would build.
     *
     * @param keys the keys, as for {@link FuseOptions.Builder#keys(Object...)}
     * @param docs the documents
     * @return the index
     */
    public static FuseIndex create(List<?> keys, List<?> docs) {
        return create(keys, docs, FuseOptions.DEFAULTS);
    }

    /**
     * Fuse.createIndex(keys, docs, {getFn, fieldNormWeight}).
     *
     * @param keys the keys
     * @param docs the documents
     * @param options where the getter and the field norm weight come from
     * @return the index
     */
    public static FuseIndex create(List<?> keys, List<?> docs, FuseOptions options) {
        FuseIndex index = new FuseIndex(options.getFn, options.fieldNormWeight);
        List<Key> made = new ArrayList<>();
        for (Object k : keys) {
            made.add(Key.create(k));
        }
        index.setKeys(made);
        index.docs = docs;
        index.create();
        return index;
    }

    /**
     * Fuse.parseIndex: loads an index saved with {@link #toJson()} or with
     * {@code JSON.stringify(fuse.getIndex())} in Fuse.js.
     *
     * @param json the saved index
     * @return the index
     */
    public static FuseIndex parse(String json) {
        return parse(JsonText.parse(json), FuseOptions.DEFAULTS);
    }

    /**
     * Fuse.parseIndex(data, {getFn, fieldNormWeight}).
     *
     * @param json the saved index
     * @param options where the getter and field norm weight for documents added later come from
     * @return the index
     */
    public static FuseIndex parse(String json, FuseOptions options) {
        return parse(JsonText.parse(json), options);
    }

    /**
     * Loads an index from its JSON already read into maps and lists, as {@link #toMap()} gives it.
     *
     * @param data the index: a map with "keys" and "records"
     * @param options where the getter and field norm weight for documents added later come from
     * @return the index
     */
    public static FuseIndex parse(Object data, FuseOptions options) {
        if (!(data instanceof Map)) {
            throw new FuseException("A saved index must be an object with keys and records");
        }
        Map<?, ?> m = (Map<?, ?>) data;
        FuseIndex index = new FuseIndex(options.getFn, options.fieldNormWeight);
        List<Key> keys = new ArrayList<>();
        if (Js.isArray(m.get("keys"))) {
            for (Object k : Js.items(m.get("keys"))) {
                keys.add(Key.fromJson(k));
            }
        }
        index.setKeys(keys);
        List<Record> records = new ArrayList<>();
        if (Js.isArray(m.get("records"))) {
            for (Object r : Js.items(m.get("records"))) {
                records.add(recordFromJson(r));
            }
        }
        index.records = records;
        return index;
    }

    private static Record recordFromJson(Object value) {
        if (!(value instanceof Map)) {
            throw new FuseException("Each record in a saved index must be an object");
        }
        Map<?, ?> m = (Map<?, ?>) value;
        int i = m.get("i") instanceof Number ? ((Number) m.get("i")).intValue() : -1;
        if (!(m.get("$") instanceof Map)) {
            Object v = m.get("v");
            return new Record(i, v == null ? null : Js.string(v), number(m.get("n")), null);
        }
        Map<?, ?> f = (Map<?, ?>) m.get("$");
        TreeSet<Integer> slots = new TreeSet<>();
        for (Object k : f.keySet()) {
            String key = String.valueOf(k);
            if (JsonText.isIndexKey(key) && key.length() < 10) {
                slots.add(Integer.parseInt(key));
            }
        }
        Object[] fields = new Object[slots.isEmpty() ? 0 : slots.last() + 1];
        for (int slot : slots) {
            Object v = f.get(Integer.toString(slot));
            if (Js.isArray(v)) {
                List<Sub> subs = new ArrayList<>();
                for (Object s : Js.items(v)) {
                    subs.add(subFromJson(s));
                }
                fields[slot] = subs;
            } else if (v instanceof Map) {
                fields[slot] = subFromJson(v);
            }
        }
        return new Record(i, null, null, fields);
    }

    private static Sub subFromJson(Object value) {
        if (!(value instanceof Map)) {
            throw new FuseException("Each value in a saved index must be an object");
        }
        Map<?, ?> m = (Map<?, ?>) value;
        Object v = m.get("v");
        Object i = m.get("i");
        return new Sub(v == null ? null : Js.string(v), i instanceof Number ? (Integer) ((Number) i).intValue() : null, number(m.get("n")));
    }

    private static Double number(Object v) {
        return v instanceof Number ? ((Number) v).doubleValue() : null;
    }

    void setKeys(List<Key> keys) {
        this.keys = keys;
        this.keysMap = new HashMap<>();
        for (int i = 0; i < keys.size(); i++) {
            keysMap.put(keys.get(i).id, i);
        }
    }

    void setSources(List<?> docs) {
        this.docs = docs;
    }

    void create() {
        if (isCreated || docs.isEmpty()) {
            return;
        }
        isCreated = true;
        List<Record> out = new ArrayList<>(docs.size());
        if (Js.isString(docs.get(0))) {
            for (int i = 0; i < docs.size(); i++) {
                Record r = stringRecord(docs.get(i), i);
                if (r != null) {
                    out.add(r);
                }
            }
        } else {
            for (int i = 0; i < docs.size(); i++) {
                out.add(objectRecord(docs.get(i), i));
            }
        }
        records = out;
        norm.clear();
    }

    Record add(Object doc, int docIndex) {
        if (docIndex < 0) {
            throw new FuseException(INVALID_DOC_INDEX);
        }
        if (Js.isString(doc)) {
            Record r = stringRecord(doc, docIndex);
            if (r != null) {
                records.add(r);
            }
            return r;
        }
        Record r = objectRecord(doc, docIndex);
        records.add(r);
        return r;
    }

    void removeAt(int idx) {
        if (idx < 0) {
            throw new FuseException(INVALID_DOC_INDEX);
        }
        for (int i = 0; i < records.size(); i++) {
            if (records.get(i).i == idx) {
                records.remove(i);
                break;
            }
        }
        for (Record r : records) {
            if (r.i > idx) {
                r.i -= 1;
            }
        }
    }

    void removeAll(List<Integer> indices) {
        TreeSet<Integer> remove = new TreeSet<>();
        for (Integer v : indices) {
            if (v != null && v >= 0) {
                remove.add(v);
            }
        }
        if (remove.isEmpty()) {
            return;
        }
        List<Record> kept = new ArrayList<>(records.size());
        for (Record r : records) {
            if (!remove.contains(r.i)) {
                kept.add(r);
            }
        }
        records = kept;
        int[] sorted = new int[remove.size()];
        int k = 0;
        for (int v : remove) {
            sorted[k++] = v;
        }
        for (Record r : records) {
            int lo = 0;
            int hi = sorted.length;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (sorted[mid] < r.i) {
                    lo = mid + 1;
                } else {
                    hi = mid;
                }
            }
            r.i -= lo;
        }
    }

    /** A record's value for a key id, or null. */
    Object valueForKeyId(Record record, String keyId) {
        Integer slot = keysMap.get(keyId);
        return slot == null ? null : record.field(slot);
    }

    /**
     * The number of records: documents with text, for a list of strings; every document, for objects.
     *
     * @return the number of records
     */
    public int size() {
        return records.size();
    }

    private Record stringRecord(Object doc, int docIndex) {
        if (doc == null) {
            return null;
        }
        String text = doc.toString();
        if (Text.isBlank(text)) {
            return null;
        }
        return new Record(docIndex, text, norm.get(text), null);
    }

    private Record objectRecord(Object doc, int docIndex) {
        Object[] fields = new Object[keys.size()];
        for (int k = 0; k < keys.size(); k++) {
            Key key = keys.get(k);
            Object value = key.getFn != null ? key.getFn.apply(doc) : getFn.apply(doc, key.path);
            if (value == null) {
                continue;
            }
            if (Js.isArray(value)) {
                List<Sub> subs = new ArrayList<>();
                List<Object> items = Js.items(value);
                for (int i = 0; i < items.size(); i++) {
                    Object item = items.get(i);
                    if (item == null) {
                        continue;
                    }
                    if (Js.isString(item)) {
                        String text = item.toString();
                        if (!Text.isBlank(text)) {
                            subs.add(new Sub(text, i, norm.get(text)));
                        }
                    } else {
                        Object v = Js.prop(item, "v");
                        if (v != null) {
                            String text = Js.isString(v) ? v.toString() : Js.toString(v);
                            if (!Text.isBlank(text)) {
                                Object at = Js.prop(item, "i");
                                subs.add(new Sub(text, at instanceof Number ? (Integer) ((Number) at).intValue() : null, norm.get(text)));
                            }
                        }
                    }
                }
                fields[k] = subs;
            } else if (Js.isString(value) && !Text.isBlank(value.toString())) {
                String text = value.toString();
                fields[k] = new Sub(text, null, norm.get(text));
            }
        }
        return new Record(docIndex, null, null, fields);
    }

    /**
     * The index as maps and lists, in the shape of Fuse.js's {@code index.toJSON()}.
     *
     * @return {@code {keys, records}}
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> k = new ArrayList<>();
        for (Key key : keys) {
            k.add(key.toMap());
        }
        m.put("keys", k);
        List<Object> r = new ArrayList<>(records.size());
        for (Record record : records) {
            r.add(record.toMap());
        }
        m.put("records", r);
        return m;
    }

    /**
     * The index as JSON, the same text as {@code JSON.stringify(index)} in Fuse.js.
     *
     * @return the JSON text
     */
    public String toJson() {
        return JsonText.stringify(toMap());
    }

    @Override
    public String toString() {
        return "FuseIndex(" + keys.size() + " keys, " + records.size() + " records)";
    }
}
