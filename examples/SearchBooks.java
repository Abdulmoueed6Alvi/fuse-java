import io.github.abdulmoueed6alvi.fuse.Fuse;
import io.github.abdulmoueed6alvi.fuse.FuseIndex;
import io.github.abdulmoueed6alvi.fuse.FuseKey;
import io.github.abdulmoueed6alvi.fuse.FuseOptions;
import io.github.abdulmoueed6alvi.fuse.FuseQuery;
import io.github.abdulmoueed6alvi.fuse.FuseResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Run from the project folder after mvn package:
 * java -cp target/classes examples/SearchBooks.java
 */
public class SearchBooks {
    public static class Book {
        public final String title;
        public final String author;

        Book(String title, String author) {
            this.title = title;
            this.author = author;
        }
    }

    public static void main(String[] args) throws Exception {
        List<Book> books = List.of(
            new Book("Old Man's War", "John Scalzi"),
            new Book("The Lock Artist", "Steve Hamilton"),
            new Book("HTML5", "Remy Sharp"),
            new Book("Right Ho Jeeves", "P.D. Woodhouse"),
            new Book("The Code of the Wooster", "P.D. Woodhouse"));

        FuseOptions options = FuseOptions.builder()
            .keys(FuseKey.of("title").weight(2), "author")
            .includeScore(true)
            .includeMatches(true)
            .build();
        Fuse<Book> fuse = new Fuse<>(books, options);

        for (FuseResult<Book> r : fuse.search("jeves woodhose")) {
            System.out.printf("%.3f  %s, %s%n", r.score(), r.item().title, r.item().author);
        }

        // Extended search: every term must hold in the same key, so search the title alone.
        Fuse<Book> extended = new Fuse<>(books, options.toBuilder().keys("title").useExtendedSearch(true).build());
        System.out.println("starts with \"the\", not \"code\": " + extended.search("^the !code").get(0).item().title);

        System.out.println("logical: " + fuse.search(FuseQuery.and(
            FuseQuery.key("author", "woodhouse"), FuseQuery.key("title", "jeeves"))).get(0).item().title);

        // Build the index once and save it; Fuse.parseIndex loads it in the browser.
        FuseIndex index = Fuse.createIndex(options.keys(), books);
        Path file = Files.createTempFile("books-index", ".json");
        Files.writeString(file, index.toJson());
        System.out.println("index saved to " + file + " (" + Files.size(file) + " bytes)");
    }
}
