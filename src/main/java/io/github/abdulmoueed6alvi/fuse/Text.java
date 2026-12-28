package io.github.abdulmoueed6alvi.fuse;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Text handling as JavaScript does it: toLowerCase, trim, normalize("NFD") and String(value). */
final class Text {
    private Text() {
    }

    /** Whether a character matches JavaScript's \\s. */
    static boolean isJsSpace(char c) {
        switch (c) {
            case '\t': case '\n': case 0x0B: case '\f': case '\r': case ' ': case 0xA0: case 0x1680:
            case 0x2028: case 0x2029: case 0x202F: case 0x205F: case 0x3000: case 0xFEFF:
                return true;
            default:
                return c >= 0x2000 && c <= 0x200A;
        }
    }

    /** String.prototype.toLowerCase, with the Unicode data of Node.js (see {@link UnicodeData}). */
    static String toLowerCase(String text) {
        StringBuilder out = null;
        int n = text.length();
        for (int i = 0; i < n; ) {
            int cp = text.codePointAt(i);
            int width = Character.charCount(cp);
            String replacement = null;
            if (cp == 0x130) {
                replacement = "i\u0307";
            } else if (cp == 0x3A3) {
                replacement = isFinalSigma(text, i) ? "\u03C2" : "\u03C3";
            } else {
                int lower = lowerCodePoint(cp);
                if (lower != cp) {
                    replacement = new String(Character.toChars(lower));
                }
            }
            if (replacement != null && out == null) {
                out = new StringBuilder(n);
                out.append(text, 0, i);
            }
            if (out != null) {
                if (replacement != null) {
                    out.append(replacement);
                } else {
                    out.append(text, i, i + width);
                }
            }
            i += width;
        }
        return out == null ? text : out.toString();
    }

    static int lowerCodePoint(int cp) {
        int[] runs = UnicodeData.LOWERCASE;
        int lo = 0;
        int hi = runs.length / 4 - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int first = runs[mid * 4];
            int last = runs[mid * 4 + 1];
            if (cp < first) {
                hi = mid - 1;
            } else if (cp > last) {
                lo = mid + 1;
            } else {
                int step = runs[mid * 4 + 2];
                return (cp - first) % step == 0 ? cp + runs[mid * 4 + 3] : cp;
            }
        }
        return cp;
    }

    // Final_Sigma as ICU checks it: a cased letter before (skipping case-ignorable
    // characters) and none after.
    private static boolean isFinalSigma(String text, int index) {
        int i = index;
        boolean casedBefore = false;
        while (i > 0) {
            int cp = text.codePointBefore(i);
            i -= Character.charCount(cp);
            if (in(UnicodeData.CASE_IGNORABLE, cp)) {
                continue;
            }
            casedBefore = in(UnicodeData.CASED, cp);
            break;
        }
        if (!casedBefore) {
            return false;
        }
        int j = index + 1;
        while (j < text.length()) {
            int cp = text.codePointAt(j);
            j += Character.charCount(cp);
            if (in(UnicodeData.CASE_IGNORABLE, cp)) {
                continue;
            }
            return !in(UnicodeData.CASED, cp);
        }
        return true;
    }

    static boolean in(int[] ranges, int cp) {
        int lo = 0;
        int hi = ranges.length / 2 - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (cp < ranges[mid * 2]) {
                hi = mid - 1;
            } else if (cp > ranges[mid * 2 + 1]) {
                lo = mid + 1;
            } else {
                return true;
            }
        }
        return false;
    }

    /** String.prototype.trim. */
    static String trim(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && isJsSpace(s.charAt(start))) {
            start++;
        }
        while (end > start && isJsSpace(s.charAt(end - 1))) {
            end--;
        }
        return start == 0 && end == s.length() ? s : s.substring(start, end);
    }

    /** Fuse's isBlank: nothing but white space. */
    static boolean isBlank(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!isJsSpace(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static final java.util.Map<Integer, int[]> DECOMPOSITIONS = new java.util.HashMap<>();

    static {
        int[] d = UnicodeData.DECOMPOSITION;
        for (int i = 0; i < d.length; ) {
            int cp = d[i];
            int n = d[i + 1];
            DECOMPOSITIONS.put(cp, java.util.Arrays.copyOfRange(d, i + 2, i + 2 + n));
            i += 2 + n;
        }
    }

    /**
     * String.prototype.normalize("NFD"). Each character is first replaced by
     * its decomposition from Node.js's Unicode data, then Java's Normalizer
     * decomposes Hangul syllables and puts combining marks in canonical order.
     */
    static String nfd(String s) {
        boolean ascii = true;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) >= 0xC0) {
                ascii = false;
                break;
            }
        }
        if (ascii) {
            return s;
        }
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            int[] parts = DECOMPOSITIONS.get(cp);
            if (parts == null) {
                out.appendCodePoint(cp);
            } else {
                for (int p : parts) {
                    out.appendCodePoint(p);
                }
            }
            i += Character.charCount(cp);
        }
        return java.text.Normalizer.normalize(out, java.text.Normalizer.Form.NFD);
    }

    /** Whether a code point is in [\p{L}\p{M}\p{N}_]. */
    static boolean isWordCodePoint(int cp) {
        if (cp < 0x80) {
            return (cp >= 'a' && cp <= 'z') || (cp >= 'A' && cp <= 'Z') || (cp >= '0' && cp <= '9') || cp == '_';
        }
        return in(UnicodeData.WORD, cp);
    }
}
