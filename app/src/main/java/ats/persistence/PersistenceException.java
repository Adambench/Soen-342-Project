package ats.persistence;

/** The database could not be read or written. The program stops, because memory and database may differ. */
public class PersistenceException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
