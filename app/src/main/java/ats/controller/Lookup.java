package ats.controller;

import ats.domain.BookingException;

final class Lookup {
    private Lookup() {
    }

    /** Returns the value, or reports the message when it is null. */
    static <T> T require(T value, String message) {
        if (value == null) {
            throw new BookingException(message);
        }
        return value;
    }
}
