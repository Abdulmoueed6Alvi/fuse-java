package io.github.abdulmoueed6alvi.fuse;

/** A result as a {@link FuseOptions.Builder#sortFn(java.util.Comparator) sortFn} sees it. */
public interface FuseCandidate {
    /** @return the document's position in the list */
    int refIndex();

    /** @return the score: 0 is a perfect match, 1 no match */
    double score();

    /** @return the document */
    Object item();
}
