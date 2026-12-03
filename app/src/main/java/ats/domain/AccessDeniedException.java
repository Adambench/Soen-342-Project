package ats.domain;

/** The current user's role does not allow the operation. */
public class AccessDeniedException extends BookingException {
    private static final long serialVersionUID = 1L;

    public AccessDeniedException(String message) {
        super(message);
    }
}
