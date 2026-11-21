package id.ac.ui.cs.apap.simbg5.exception;

import org.springframework.http.HttpStatus;

/**
 * Maps to HTTP 404 Not Found.
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }

    public NotFoundException(String message, Object data) {
        super(HttpStatus.NOT_FOUND, message, data);
    }
}
