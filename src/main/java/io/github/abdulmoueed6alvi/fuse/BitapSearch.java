package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.List;

/** Fuse.js's fuzzy search: the Bitap algorithm, in chunks of 32 characters. */
final class BitapSearch implements Searcher {
    static final int MAX_BITS = 32;

    /** createPatternAlphabet: for each character, the bits of its positions in the pattern. */
    static final class Alphabet {
        private final int[] ascii = new int[128];
        private final char[] other;
        private final int[] otherMask;
        private int otherCount;

        Alphabet(String pattern) {
            int len = pattern.length();
            other = new char[len];
            otherMask = new int[len];
            for (int i = 0; i < len; i++) {
                char c = pattern.charAt(i);
                int bit = 1 << (len - i - 1);
                if (c < 128) {
                    ascii[c] |= bit;
                } else {
                    int k = indexOf(c);
                    if (k < 0) {
                        other[otherCount] = c;
                        k = otherCount++;
                    }
                    otherMask[k] |= bit;
                }
            }
        }

        private int indexOf(char c) {
            for (int k = 0; k < otherCount; k++) {
                if (other[k] == c) {
                    return k;
                }
            }
            return -1;
        }

        int get(char c) {
            if (c < 128) {
                return ascii[c];
            }
            int k = indexOf(c);
            return k < 0 ? 0 : otherMask[k];
        }
    }

    private static final class Chunk {
        final String pattern;
        final Alphabet alphabet;
        final int startIndex;

        Chunk(String pattern, int startIndex) {
            this.pattern = pattern;
            this.alphabet = new Alphabet(pattern);
            this.startIndex = startIndex;
        }
    }

    final String pattern;
    private final List<Chunk> chunks = new ArrayList<>();
    private final int location;
    private final double threshold;
    private final double distance;
    private final boolean includeMatches;
    private final boolean findAllMatches;
    private final int minMatchCharLength;
    private final boolean isCaseSensitive;
    private final boolean ignoreDiacritics;
    private final boolean ignoreLocation;

    BitapSearch(String pattern, int location, double threshold, double distance, boolean includeMatches,
                boolean findAllMatches, int minMatchCharLength, boolean isCaseSensitive, boolean ignoreDiacritics,
                boolean ignoreLocation) {
        this.location = location;
        this.threshold = threshold;
        this.distance = distance;
        this.includeMatches = includeMatches;
        this.findAllMatches = findAllMatches;
        this.minMatchCharLength = minMatchCharLength;
        this.isCaseSensitive = isCaseSensitive;
        this.ignoreDiacritics = ignoreDiacritics;
        this.ignoreLocation = ignoreLocation;
        pattern = isCaseSensitive ? pattern : Text.toLowerCase(pattern);
        pattern = ignoreDiacritics ? Diacritics.strip(pattern) : pattern;
        this.pattern = pattern;
        int len = pattern.length();
        if (len == 0) {
            return;
        }
        if (len > MAX_BITS) {
            int i = 0;
            int remainder = len % MAX_BITS;
            int end = len - remainder;
            while (i < end) {
                chunks.add(new Chunk(pattern.substring(i, i + MAX_BITS), i));
                i += MAX_BITS;
            }
            if (remainder != 0) {
                int startIndex = len - MAX_BITS;
                chunks.add(new Chunk(pattern.substring(startIndex), startIndex));
            }
        } else {
            chunks.add(new Chunk(pattern, 0));
        }
    }

    @Override
    public SearchResult searchIn(String text) {
        text = isCaseSensitive ? text : Text.toLowerCase(text);
        text = ignoreDiacritics ? Diacritics.strip(text) : text;
        if (pattern.equals(text)) {
            if (text.length() < minMatchCharLength) {
                return SearchResult.noMatch();
            }
            SearchResult result = new SearchResult(true, 0);
            if (includeMatches) {
                List<int[]> indices = new ArrayList<>(1);
                indices.add(new int[] {0, text.length() - 1});
                result.indices = indices;
            }
            return result;
        }
        List<int[]> allIndices = new ArrayList<>();
        double totalScore = 0;
        boolean hasMatches = false;
        for (Chunk chunk : chunks) {
            SearchResult r = search(text, chunk.pattern, chunk.alphabet, location + chunk.startIndex, distance, threshold,
                findAllMatches, minMatchCharLength, includeMatches, ignoreLocation);
            if (r.isMatch) {
                hasMatches = true;
            }
            totalScore += r.score;
            if (r.isMatch && r.indices != null) {
                allIndices.addAll(r.indices);
            }
        }
        SearchResult result = new SearchResult(hasMatches, hasMatches ? totalScore / chunks.size() : 1);
        if (hasMatches && includeMatches) {
            result.indices = mergeIndices(allIndices);
        }
        return result;
    }

    /** Fuse.js's bitap search of one chunk of at most 32 characters. */
    static SearchResult search(String text, String pattern, Alphabet alphabet, int location, double distance, double threshold,
                               boolean findAllMatches, int minMatchCharLength, boolean includeMatches, boolean ignoreLocation) {
        if (pattern.length() > MAX_BITS) {
            throw new FuseException("Pattern length exceeds max of " + MAX_BITS + ".");
        }
        int patternLen = pattern.length();
        int textLen = text.length();
        int expectedLocation = Math.max(0, Math.min(location, textLen));
        double currentThreshold = threshold;
        int bestLocation = expectedLocation;
        boolean computeMatches = minMatchCharLength > 1 || includeMatches;
        boolean[] matchMask = computeMatches ? new boolean[textLen] : null;
        int index;
        while ((index = text.indexOf(pattern, bestLocation)) > -1) {
            double score = score(0, index, patternLen, expectedLocation, distance, ignoreLocation);
            currentThreshold = Math.min(score, currentThreshold);
            bestLocation = index + patternLen;
            if (computeMatches) {
                for (int i = 0; i < patternLen; i++) {
                    matchMask[index + i] = true;
                }
            }
        }
        bestLocation = -1;
        int[] lastBitArr = new int[0];
        double finalScore = 1;
        int bestErrors = 0;
        int binMax = patternLen + textLen;
        int mask = 1 << (patternLen - 1);
        for (int i = 0; i < patternLen; i++) {
            int binMin = 0;
            int binMid = binMax;
            while (binMin < binMid) {
                if (score(i, expectedLocation + binMid, patternLen, expectedLocation, distance, ignoreLocation) <= currentThreshold) {
                    binMin = binMid;
                } else {
                    binMax = binMid;
                }
                binMid = binMin + (binMax - binMin) / 2;
            }
            binMax = binMid;
            int start = Math.max(1, expectedLocation - binMid + 1);
            int finish = findAllMatches ? textLen : Math.min(expectedLocation + binMid, textLen) + patternLen;
            int[] bitArr = new int[finish + 2];
            bitArr[finish + 1] = (1 << i) - 1;
            for (int j = finish; j >= start; j--) {
                int currentLocation = j - 1;
                int charMatch = currentLocation < textLen ? alphabet.get(text.charAt(currentLocation)) : 0;
                bitArr[j] = ((bitArr[j + 1] << 1) | 1) & charMatch;
                if (i != 0) {
                    int next = j + 1 < lastBitArr.length ? lastBitArr[j + 1] : 0;
                    int here = j < lastBitArr.length ? lastBitArr[j] : 0;
                    bitArr[j] |= ((next | here) << 1) | 1 | next;
                }
                if ((bitArr[j] & mask) != 0) {
                    finalScore = score(i, currentLocation, patternLen, expectedLocation, distance, ignoreLocation);
                    if (finalScore <= currentThreshold) {
                        currentThreshold = finalScore;
                        bestLocation = currentLocation;
                        bestErrors = i;
                        if (bestLocation <= expectedLocation) {
                            break;
                        }
                        start = Math.max(1, 2 * expectedLocation - bestLocation);
                    }
                }
            }
            if (score(i + 1, expectedLocation, patternLen, expectedLocation, distance, ignoreLocation) > currentThreshold) {
                break;
            }
            lastBitArr = bitArr;
        }
        if (computeMatches && bestLocation >= 0) {
            int matchEnd = Math.min(textLen - 1, bestLocation + patternLen - 1 + bestErrors);
            for (int k = bestLocation; k <= matchEnd; k++) {
                if (alphabet.get(text.charAt(k)) != 0) {
                    matchMask[k] = true;
                }
            }
        }
        SearchResult result = new SearchResult(bestLocation >= 0, Math.max(0.001, finalScore));
        if (computeMatches) {
            List<int[]> indices = convertMaskToIndices(matchMask, minMatchCharLength);
            if (indices.isEmpty()) {
                result.isMatch = false;
            } else if (includeMatches) {
                result.indices = indices;
            }
        }
        return result;
    }

    private static double score(int errors, int currentLocation, int patternLen, int expectedLocation, double distance,
                                boolean ignoreLocation) {
        double accuracy = (double) errors / patternLen;
        if (ignoreLocation) {
            return accuracy;
        }
        int proximity = Math.abs(expectedLocation - currentLocation);
        if (distance == 0 || Double.isNaN(distance)) {
            return proximity != 0 ? 1 : accuracy;
        }
        return accuracy + proximity / distance;
    }

    static List<int[]> convertMaskToIndices(boolean[] matchmask, int minMatchCharLength) {
        List<int[]> indices = new ArrayList<>();
        int start = -1;
        int i = 0;
        int len = matchmask.length;
        for (; i < len; i++) {
            boolean match = matchmask[i];
            if (match && start == -1) {
                start = i;
            } else if (!match && start != -1) {
                int end = i - 1;
                if (end - start + 1 >= minMatchCharLength) {
                    indices.add(new int[] {start, end});
                }
                start = -1;
            }
        }
        if (i > 0 && matchmask[i - 1] && i - start >= minMatchCharLength) {
            indices.add(new int[] {start, i - 1});
        }
        return indices;
    }

    /** Fuse.js's mergeIndices: sorts the ranges and joins those that touch or overlap. */
    static List<int[]> mergeIndices(List<int[]> indices) {
        if (indices.size() <= 1) {
            return indices;
        }
        indices.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
        List<int[]> merged = new ArrayList<>();
        merged.add(indices.get(0));
        for (int i = 1; i < indices.size(); i++) {
            int[] last = merged.get(merged.size() - 1);
            int[] curr = indices.get(i);
            if (curr[0] <= last[1] + 1) {
                last[1] = Math.max(last[1], curr[1]);
            } else {
                merged.add(curr);
            }
        }
        return merged;
    }
}
