package com.skynet.exception;

import java.sql.SQLException;

/**
 * Unchecked wrapper for MySQL problems. JdbcAirlineStore throws it after rolling back, and the
 * service then undoes its in-memory change, so memory and the database stay the same.
 * Like AccessDeniedException it extends IllegalStateException, so the menus already catch it.
 */
public class DatabaseException extends IllegalStateException {
    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(SQLException cause) {
        super("MySQL: " + firstLine(cause.getMessage()) + " (SQLState " + cause.getSQLState()
                + "). Nothing was changed.", cause);
    }

    /** MySQL messages can span several lines; the first one is enough for the user. */
    private static String firstLine(String message) {
        return message == null ? "unknown error" : message.split("\\R", 2)[0];
    }
}
