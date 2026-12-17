package com.skynet.exception;

/**
 * Thrown when a role tries something its permissions do not allow, e.g. a passenger opening
 * someone else's ticket. It extends IllegalStateException so the menus' normal error handling
 * prints it as "ERROR: ..." without extra catch blocks.
 */
public class AccessDeniedException extends IllegalStateException {
    public AccessDeniedException(String message) {
        super(message);
    }
}
