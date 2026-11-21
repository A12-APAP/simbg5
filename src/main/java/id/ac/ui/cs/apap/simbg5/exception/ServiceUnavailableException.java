package id.ac.ui.cs.apap.simbg5.exception;

import org.springframework.http.HttpStatus;

/**
 * Maps to HTTP 503. Thrown when another SIMBG service is down or times out.
 */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    public ServiceUnavailableException(String message, Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message, null, cause);
    }
}
