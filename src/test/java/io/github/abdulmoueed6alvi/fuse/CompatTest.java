package io.github.abdulmoueed6alvi.fuse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Compares this library with Fuse.js 7.5.0. src/test/js/compat.mjs makes
 * random scenarios (documents, keys and weights, every option, string,
 * extended and logical queries, limits, adds and removes, saved indexes and
 * Fuse.match calls) and runs them in JavaScript; this test runs them in Java
 * and compares every result, score, match range and the final index, byte for
 * byte. Skipped without node and {@code npm ci} in src/test/js, unless
 * FUSE_REQUIRE_JS=1. FUSE_RANDOM_CASES and FUSE_RANDOM_START pick the scenarios.
 */
class CompatTest {
    private static int env(String name, int fallback) {
        String v = System.getenv(name);
        return v == null || v.isEmpty() ? fallback : Integer.parseInt(v);
    }

    @Test
    void powMatchesV8() throws Exception {
        String out = Node.compat("", "pow", "100000");
        int checked = 0;
        List<String> wrong = new ArrayList<>();
        for (String line : out.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            String[] p = line.split(" ");
            double x = parse(p[0]);
            double y = parse(p[1]);
            double expected = parse(p[2]);
            double actual = JsMath.pow(x, y);
            checked++;
            if (Double.doubleToLongBits(actual) != Double.doubleToLongBits(expected)) {
                wrong.add(line + " vs " + actual);
            }
        }
        assertTrue(checked > 100000);
        assertTrue(wrong.isEmpty(), wrong.size() + " differ: " + wrong.subList(0, Math.min(5, wrong.size())));
    }

    private static double parse(String s) {
        switch (s) {
            case "Infinity": return Double.POSITIVE_INFINITY;
            case "-Infinity": return Double.NEGATIVE_INFINITY;
            case "NaN": return Double.NaN;
            default: return Double.parseDouble(s);
        }
    }

    @Test
    void randomScenariosMatchFuseJs() throws Exception {
        int count = env("FUSE_RANDOM_CASES", 400);
        int start = env("FUSE_RANDOM_START", 0);
        int done = 0;
        int failures = 0;
        String first = null;
        for (int from = start; from < start + count; from += 100) {
            int n = Math.min(100, start + count - from);
            String lines = Node.compat("", Integer.toString(from), Integer.toString(n));
            for (String line : lines.split("\n")) {
                if (line.isEmpty()) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> c = (Map<String, Object>) JsonText.parse(line);
                String expected = (String) c.get("expected");
                String actual;
                try {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> scenario = (Map<String, Object>) c.get("scenario");
                    actual = JsonText.stringify(run(scenario));
                } catch (RuntimeException e) {
                    actual = "exception: " + e;
                }
                done++;
                if (!expected.equals(actual)) {
                    failures++;
                    if (first == null) {
                        first = "seed " + c.get("seed") + ":\n  js:   " + expected + "\n  java: " + actual;
                    }
                }
            }
        }
        assertEquals(count, done);
        assertTrue(failures == 0, failures + " of " + count + " scenarios differ, first:\n" + first);
    }

    private static String errorText(RuntimeException e) {
        if (e instanceof FuseException) {
            return e.getMessage();
        }
        if (e instanceof IllegalStateException) {
            return "TypeError";
        }
        throw e;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> run(Map<String, Object> s) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> o = (Map<String, Object>) s.get("options");
        List<Object> docs = (List<Object>) s.get("docs");
        try {
            FuseOptions options = FuseOptions.fromMap(o);
            FuseIndex index = null;
            if (Boolean.TRUE.equals(s.get("parsedIndex"))) {
                FuseIndex made = FuseIndex.create(options.keys(), docs, options);
                index = FuseIndex.parse(made.toJson(), options);
            }
            Fuse<Object> fuse = new Fuse<>(docs, options, index);
            List<Object> steps = new ArrayList<>();
            for (Object item : (List<Object>) s.get("steps")) {
                Map<String, Object> step = (Map<String, Object>) item;
                try {
                    String op = (String) step.get("op");
                    if (op.equals("add")) {
                        fuse.add(step.get("doc"));
                        steps.add(null);
                    } else if (op.equals("removeAt")) {
                        fuse.removeAt(((Number) step.get("index")).intValue());
                        steps.add(null);
                    } else if (op.equals("remove")) {
                        List<Object> indices = (List<Object>) step.get("indices");
                        steps.add(fuse.remove((doc, i) -> indices.contains(i)).size());
                    } else {
                        int limit = step.get("limit") == null ? -1 : ((Number) step.get("limit")).intValue();
                        Object query = step.get("query");
                        List<FuseResult<Object>> results = query instanceof String
                            ? fuse.search((String) query, limit) : fuse.search((Map<String, Object>) query, limit);
                        List<Object> list = new ArrayList<>();
                        for (FuseResult<Object> r : results) {
                            list.add(r.toMap());
                        }
                        steps.add(list);
                    }
                } catch (RuntimeException e) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("error", errorText(e));
                    steps.add(err);
                }
            }
            out.put("steps", steps);
            out.put("index", fuse.getIndex().toJson());
        } catch (RuntimeException e) {
            out.put("error", errorText(e));
        }
        List<Object> matches = new ArrayList<>();
        for (Object item : (List<Object>) s.get("matches")) {
            Map<String, Object> m = (Map<String, Object>) item;
            try {
                matches.add(Fuse.match((String) m.get("pattern"), (String) m.get("text"),
                    FuseOptions.fromMap((Map<String, Object>) m.get("options"))).toMap());
            } catch (RuntimeException e) {
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("error", errorText(e));
                matches.add(err);
            }
        }
        out.put("matches", matches);
        return out;
    }
}
