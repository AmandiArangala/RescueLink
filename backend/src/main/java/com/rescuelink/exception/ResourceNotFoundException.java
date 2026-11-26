package com.rescuelink.exception;

/**
 * Thrown when an entity requested by ID does not exist in the database.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
