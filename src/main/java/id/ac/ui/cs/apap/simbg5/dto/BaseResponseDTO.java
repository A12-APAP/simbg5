package id.ac.ui.cs.apap.simbg5.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import java.time.OffsetDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;

/**
 * Envelope used by every SIMBG endpoint, including error responses.
 * The {@code status} field always equals the HTTP status code.
 */
public record BaseResponseDTO<T>(
        int status,
        String message,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
        OffsetDateTime timestamp,
        T data) {

    public static final String DEFAULT_SUCCESS_MESSAGE = "Success";

    public static <T> BaseResponseDTO<T> of(HttpStatusCode status, String message, T data) {
        return new BaseResponseDTO<>(status.value(), message, OffsetDateTime.now(TimeConfig.ZONE), data);
    }

    public static <T> BaseResponseDTO<T> ok(T data) {
        return of(HttpStatus.OK, DEFAULT_SUCCESS_MESSAGE, data);
    }

    public ResponseEntity<BaseResponseDTO<T>> toResponseEntity() {
        return ResponseEntity.status(status).body(this);
    }
}
