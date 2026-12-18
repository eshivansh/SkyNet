package com.skynet.exception;

import java.sql.SQLException;

public class DatabaseException extends IllegalStateException {

    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(SQLException cause) {
        super("MySQL: " + firstLine(cause.getMessage()) + " (SQLState " + cause.getSQLState() + ")", cause);
    }

    private static String firstLine(String message) {
        return message == null ? "unknown error" : message.split("\\R", 2)[0];
    }
}
