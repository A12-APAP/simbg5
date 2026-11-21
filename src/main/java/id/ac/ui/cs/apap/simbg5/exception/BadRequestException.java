package id.ac.ui.cs.apap.simbg5.exception;

import org.springframework.http.HttpStatus;

/**
 * Maps to HTTP 400 Bad Request.
 */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }

    public BadRequestException(String message, Object data) {
        super(HttpStatus.BAD_REQUEST, message, data);
    }
}
