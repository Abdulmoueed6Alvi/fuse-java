package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Splits text into terms for token search: lower case, diacritics, then the tokenizer. */
final class Analyzer {
    private final boolean isCaseSensitive;
    private final boolean ignoreDiacritics;
    private final Function<String, List<String>> tokenize;
    private boolean validated;

    Analyzer(FuseOptions options) {
        this.isCaseSensitive = options.isCaseSensitive;
        this.ignoreDiacritics = options.ignoreDiacritics;
        this.tokenize = options.tokenize;
    }

    List<String> tokenize(String text) {
        if (!isCaseSensitive) {
            text = Text.toLowerCase(text);
        }
        if (ignoreDiacritics) {
            text = Diacritics.strip(text);
        }
        if (tokenize == null) {
            return words(text);
        }
        List<String> result = tokenize.apply(text);
        if (!validated) {
            validated = true;
            if (result == null) {
                throw new FuseException("[Fuse] tokenize function must return string[]; received object.");
            }
            for (Object t : result) {
                if (!(t instanceof String)) {
                    throw new FuseException("[Fuse] tokenize function must return string[]; received array containing non-strings.");
                }
            }
        }
        return result;
    }

    /** The default tokenizer: runs of [\p{L}\p{M}\p{N}_]. */
    static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        int start = -1;
        int i = 0;
        int n = text.length();
        while (i < n) {
            int cp = text.codePointAt(i);
            boolean word = Text.isWordCodePoint(cp);
            if (word && start < 0) {
                start = i;
            } else if (!word && start >= 0) {
                out.add(text.substring(start, i));
                start = -1;
            }
            i += Character.charCount(cp);
        }
        if (start >= 0) {
            out.add(text.substring(start));
        }
        return out;
    }
}
