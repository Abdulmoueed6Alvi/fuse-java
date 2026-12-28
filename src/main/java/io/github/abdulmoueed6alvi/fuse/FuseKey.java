package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * A key to search in, with an optional weight and getter: {@code {name,
 * weight, getFn}} in Fuse.js. Plain keys can also be given as strings
 * ("author.name") or as lists of property names; this class is for keys that
 * need a weight or a getter.
 *
 * <pre>{@code
 * FuseKey.of("title").weight(2)
 * FuseKey.of(List.of("author", "name"))
 * FuseKey.of("isbn").getFn(book -> ((Book) book).isbn())
 * }</pre>
 */
public final class FuseKey {
    final Object name;
    final Double weight;
    final Function<Object, ?> getFn;

    private FuseKey(Object name, Double weight, Function<Object, ?> getFn) {
        this.name = name;
        this.weight = weight;
        this.getFn = getFn;
    }

    /**
     * A key by name; dots separate nested properties ("author.name").
     *
     * @param name the key's name
     * @return the key
     */
    public static FuseKey of(String name) {
        return new FuseKey(Objects.requireNonNull(name, "name"), null, null);
    }

    /**
     * A key by its path of property names, for names that contain dots.
     *
     * @param path the property names, outermost first
     * @return the key
     */
    public static FuseKey of(List<String> path) {
        return new FuseKey(Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(path, "path"))), null, null);
    }

    /**
     * This key with a weight. Weights are relative: Fuse divides each by the
     * sum of all weights. The default is 1.
     *
     * @param weight a positive number
     * @return the key with that weight
     * @throws FuseException later, when the Fuse is made, if the weight is not positive
     */
    public FuseKey weight(double weight) {
        return new FuseKey(name, weight, getFn);
    }

    /**
     * This key with its own getter, used in place of reading the path from the document.
     * The getter may return a string, a list of strings, or null.
     *
     * @param getFn reads the key's value from a document
     * @return the key with that getter
     */
    public FuseKey getFn(Function<Object, ?> getFn) {
        return new FuseKey(name, weight, getFn);
    }

    @Override
    public String toString() {
        return "FuseKey(" + name + (weight == null ? "" : ", weight " + weight) + ")";
    }
}
