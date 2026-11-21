package id.ac.ui.cs.apap.simbg5.exception;

import org.springframework.http.HttpStatus;

/**
 * Base type for expected business errors. {@link GlobalExceptionHandler} turns it into a
 * {@code BaseResponseDTO} whose status equals the HTTP status.
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final transient Object data;

    public ApiException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public ApiException(HttpStatus status, String message, Object data) {
        super(message);
        this.status = status;
        this.data = data;
    }

    public ApiException(HttpStatus status, String message, Object data, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.data = data;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Object getData() {
        return data;
    }
}
