package io.github.abdulmoueed6alvi.fuse;

/** An error that Fuse.js reports with the same message, such as a key weight that is not positive. */
public class FuseException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message the message, as Fuse.js words it
     */
    public FuseException(String message) {
        super(message);
    }
}
