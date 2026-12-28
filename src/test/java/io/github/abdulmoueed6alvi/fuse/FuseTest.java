package io.github.abdulmoueed6alvi.fuse;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Examples whose expected output was taken from Fuse.js 7.5.0 on Node.js 22. */
class FuseTest {
    static final List<Object> KEYS = Arrays.asList(FuseKey.of("title").weight(2), "author.firstName", "author.lastName", "tags");

    static String resource(String name) throws IOException {
        try (InputStream in = FuseTest.class.getResourceAsStream("/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @SuppressWarnings("unchecked")
    static List<Object> books() throws IOException {
        return (List<Object>) JsonText.parse(resource("books.json"));
    }

    static String json(List<? extends FuseResult<?>> results) {
        List<Object> out = new ArrayList<>();
        for (FuseResult<?> r : results) {
            out.add(r.toMap());
        }
        return JsonText.stringify(out);
    }

    /** A document class with getters, to check that beans are read like maps. */
    public static final class Author {
        private final String firstName;
        private final String lastName;

        Author(String firstName, String lastName) {
            this.firstName = firstName;
            this.lastName = lastName;
        }

        public String getFirstName() {
            return firstName;
        }

        public String getLastName() {
            return lastName;
        }
    }

    /** A book with a public field, a getter and a list. */
    public static final class Book {
        public final String title;
        private final Author author;
        private final List<String> tags;

        Book(String title, Author author, List<String> tags) {
            this.title = title;
            this.author = author;
            this.tags = tags;
        }

        public Author getAuthor() {
            return author;
        }

        public List<String> getTags() {
            return tags;
        }
    }

    @SuppressWarnings("unchecked")
    static List<Book> bookObjects() throws IOException {
        List<Book> out = new ArrayList<>();
        for (Object o : books()) {
            Map<String, Object> m = (Map<String, Object>) o;
            Map<String, Object> a = (Map<String, Object>) m.get("author");
            out.add(new Book((String) m.get("title"), new Author((String) a.get("firstName"), (String) a.get("lastName")),
                (List<String>) m.get("tags")));
        }
        return out;
    }

    @Test
    void fuzzySearchWithWeights() throws IOException {
        Fuse<Object> fuse = new Fuse<>(books(), FuseOptions.builder().keys(KEYS).includeScore(true).build());
        assertEquals("[{\"refIndex\":3,\"score\":0.8705505632961241},{\"refIndex\":4,\"score\":0.8705505632961241},"
            + "{\"refIndex\":5,\"score\":0.8705505632961241}]", json(fuse.search("jeves woodhose")));
        assertEquals("[{\"refIndex\":1,\"score\":0.1316191079545474},{\"refIndex\":6,\"score\":0.13311800418688752},"
            + "{\"refIndex\":10,\"score\":0.13311800418688752}]", json(fuse.search("the", 3)));
    }

    @Test
    void beansAndMapsGiveTheSameResults() throws IOException {
        FuseOptions options = FuseOptions.builder().keys(KEYS).includeScore(true).includeMatches(true).build();
        Fuse<Object> maps = new Fuse<>(books(), options);
        Fuse<Book> beans = new Fuse<>(bookObjects(), options);
        for (String q : new String[] {"jeves", "dan brwn", "comedy", "the lost", "satire grant"}) {
            assertEquals(json(maps.search(q)), json(beans.search(q)), q);
        }
        assertEquals("The Lost Symbol", beans.search("lost symbol").get(0).item().title);
    }

    @Test
    void extendedSearch() throws IOException {
        Fuse<Object> fuse = new Fuse<>(books(), FuseOptions.builder().keys(KEYS).includeMatches(true).useExtendedSearch(true).build());
        assertEquals("[{\"refIndex\":12,\"matches\":[{\"indices\":[[0,3]],\"value\":\"Lamb\",\"key\":\"title\"}]},"
            + "{\"refIndex\":13,\"matches\":[{\"indices\":[[0,3]],\"value\":\"Fool\",\"key\":\"title\"}]}]",
            json(fuse.search("^lamb | =fool")));
        FuseMatch m = fuse.search("^lamb").get(0).matches().get(0);
        assertEquals("title", m.key());
        assertArrayEquals(new int[] {0, 3}, m.indices().get(0));
        assertNull(m.refIndex());
    }

    @Test
    void logicalQuery() throws IOException {
        Fuse<Object> fuse = new Fuse<>(books(), FuseOptions.builder().keys(KEYS).includeScore(true).build());
        Map<String, Object> query = FuseQuery.and(FuseQuery.key("author.lastName", "brown"),
            FuseQuery.or(FuseQuery.key("title", "symbol"), FuseQuery.key("title", "code")));
        assertEquals("[{\"refIndex\":10,\"score\":0.0004245484076087506},{\"refIndex\":6,\"score\":0.0004536940426477556},"
            + "{\"refIndex\":7,\"score\":0.0006500458077258974},{\"refIndex\":16,\"score\":0.6842554289186316},"
            + "{\"refIndex\":14,\"score\":0.6950748706150519}]", json(fuse.search(query)));
        FuseException e = assertThrows(FuseException.class, () -> fuse.search(FuseQuery.and(Collections.singletonMap("title", 5))));
        assertEquals("Invalid value for key title", e.getMessage());
    }

    @Test
    void tokenSearch() throws IOException {
        Fuse<Object> fuse = new Fuse<>(books(), FuseOptions.builder().keys(KEYS).useTokenSearch(true).tokenMatch("all")
            .includeScore(true).build());
        List<FuseResult<Object>> results = fuse.search("book lies");
        assertEquals(11, results.get(0).refIndex());
        assertEquals(0.23610869271922932, results.get(0).score());
        assertEquals(10, results.size());
    }

    @Test
    void listOfStringsWithDiacritics() {
        List<String> desserts = Arrays.asList("Apple pie", "Banana bread", "Cherry tart", "Crème brûlée", "Apple crumble");
        Fuse<String> fuse = new Fuse<>(desserts, FuseOptions.builder().includeScore(true).includeMatches(true)
            .ignoreDiacritics(true).build());
        assertEquals("[{\"refIndex\":3,\"matches\":[{\"indices\":[[0,11]],\"value\":\"Crème brûlée\"}],\"score\":0},"
            + "{\"refIndex\":4,\"matches\":[{\"indices\":[[6,12]],\"value\":\"Apple crumble\"}],\"score\":0.6636955948296014}]",
            json(fuse.search("creme brulee")));
        assertEquals("Crème brûlée", fuse.search("creme brulee").get(0).item());
    }

    @Test
    void matchOneText() {
        MatchResult r = Fuse.match("wrold", "hello world", FuseOptions.builder().includeMatches(true).build());
        assertEquals("{\"isMatch\":true,\"score\":0.46,\"indices\":[[6,10]]}", r.toString());
        assertTrue(r.isMatch());
        assertFalse(Fuse.match("xyz", "hello").isMatch());
        assertThrows(FuseException.class, () -> Fuse.match("a", "a", FuseOptions.builder().useTokenSearch(true).build()));
    }

    @Test
    void indexIsTheSameAsFuseJsAndLoadsBothWays() throws IOException {
        String jsIndex = resource("books-index.json").trim();
        assertEquals(jsIndex, Fuse.createIndex(KEYS, books()).toJson());
        assertEquals(jsIndex, Fuse.createIndex(jsKeys(), books()).toJson());
        FuseOptions options = FuseOptions.builder().keys(KEYS).includeScore(true).build();
        Fuse<Object> fromJs = new Fuse<>(books(), options, Fuse.parseIndex(jsIndex));
        Fuse<Object> built = new Fuse<>(books(), options);
        assertEquals(json(built.search("jeves woodhose")), json(fromJs.search("jeves woodhose")));
        assertEquals(23, fromJs.getIndex().size());
    }

    // The keys as the Fuse.js script wrote them: {name: 'title', weight: 2}, then plain names.
    private static List<Object> jsKeys() {
        return Arrays.asList(Collections.unmodifiableMap(new java.util.LinkedHashMap<String, Object>() {
            private static final long serialVersionUID = 1L;

            {
                put("name", "title");
                put("weight", 2);
            }
        }), "author.firstName", "author.lastName", "tags");
    }

    @Test
    void addAndRemove() throws IOException {
        Fuse<Object> fuse = new Fuse<>(books(), FuseOptions.builder().keys(KEYS).build());
        int before = fuse.docs().size();
        fuse.add(Collections.singletonMap("title", "Jeeves in the Offing"));
        assertEquals(before + 1, fuse.docs().size());
        assertEquals(before, fuse.search("offing").get(0).refIndex());
        List<Object> removed = fuse.remove((doc, i) -> i < 3);
        assertEquals(3, removed.size());
        assertEquals(before - 3, fuse.search("offing").get(0).refIndex());
        fuse.removeAt(0);
        assertEquals(before - 4, fuse.search("offing").get(0).refIndex());
        assertThrows(FuseException.class, () -> fuse.removeAt(1000));
    }

    @Test
    void customGetterSortAndTokenizer() throws IOException {
        FuseOptions options = FuseOptions.builder()
            .keys(FuseKey.of("name").getFn(doc -> ((Book) doc).getAuthor().getFirstName() + " " + ((Book) doc).getAuthor().getLastName()))
            .includeScore(true)
            .sortFn(Comparator.comparingInt(FuseCandidate::refIndex).reversed())
            .build();
        Fuse<Book> fuse = new Fuse<>(bookObjects(), options);
        List<FuseResult<Book>> results = fuse.search("david maine");
        assertEquals(22, results.get(0).refIndex());
        for (int i = 1; i < results.size(); i++) {
            assertTrue(results.get(i - 1).refIndex() > results.get(i).refIndex());
        }
        Fuse<String> tokens = new Fuse<>(Arrays.asList("alpha-beta", "gamma"), FuseOptions.builder().useTokenSearch(true)
            .tokenize(Pattern.compile("[a-z]+")).build());
        assertEquals(0, tokens.search("beta").get(0).refIndex());
    }

    @Test
    void emptyQueryReturnsEverything() {
        Fuse<String> fuse = new Fuse<>(Arrays.asList("a", "b", "c"), FuseOptions.builder().includeScore(true).build());
        assertEquals(3, fuse.search("  ").size());
        assertNull(fuse.search("").get(0).score());
        assertEquals(2, fuse.search("", 2).size());
    }

    @Test
    void badKeysFailAsInFuseJs() {
        FuseException e = assertThrows(FuseException.class,
            () -> new Fuse<>(Collections.emptyList(), FuseOptions.builder().keys(FuseKey.of("title").weight(0)).build()));
        assertEquals("Property 'weight' in key 'title' must be a positive integer", e.getMessage());
        e = assertThrows(FuseException.class,
            () -> new Fuse<>(Collections.emptyList(), FuseOptions.builder().keys(Collections.singletonMap("weight", 1)).build()));
        assertEquals("Missing name property in key", e.getMessage());
    }

    @Test
    void optionsFromAFuseJsConfig() {
        @SuppressWarnings("unchecked")
        Map<String, Object> config = (Map<String, Object>) JsonText.parse(
            "{\"keys\":[\"title\",{\"name\":\"author\",\"weight\":2}],\"threshold\":0.3,\"tokenMatch\":\"all\",\"includeScore\":true}");
        FuseOptions o = FuseOptions.fromMap(config);
        assertEquals(0.3, o.threshold());
        assertEquals("all", o.tokenMatch());
        assertTrue(o.includeScore());
        assertEquals(2, o.keys().size());
        assertEquals(0.6, FuseOptions.DEFAULTS.threshold());
        assertEquals(100, o.distance());
    }

    @Test
    void getReadsThroughListsAndNumbers() {
        Map<String, Object> doc = new java.util.LinkedHashMap<>();
        doc.put("tags", Arrays.asList("a", 2, null, -0.0));
        doc.put("year", 1999);
        assertEquals("1999", Fuse.get(doc, Collections.singletonList("year")));
        assertNull(Fuse.get(doc, Collections.singletonList("nothing")));
        Object tags = Fuse.get(doc, Collections.singletonList("tags"));
        assertTrue(tags instanceof List);
        assertEquals(3, ((List<?>) tags).size());
    }
}
