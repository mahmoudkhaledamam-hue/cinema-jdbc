package com.cinema.service;

/** A business error (seat already taken, booking not found...) as opposed to a technical SQL error. */
public class BookingException extends Exception {
    public BookingException(String message) {
        super(message);
    }
}
