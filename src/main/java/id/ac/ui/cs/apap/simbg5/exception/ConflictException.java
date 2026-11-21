package id.ac.ui.cs.apap.simbg5.exception;

import org.springframework.http.HttpStatus;

/**
 * Maps to HTTP 409 Conflict.
 */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }

    public ConflictException(String message, Object data) {
        super(HttpStatus.CONFLICT, message, data);
    }
}
