package id.ac.ui.cs.apap.simbg5.exception;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Converts every exception raised by a controller into a {@link BaseResponseDTO}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    static final String VALIDATION_FAILED = "Validasi gagal";
    static final String INVALID_REQUEST = "Request tidak valid";
    static final String NOT_FOUND = "Resource tidak ditemukan";
    static final String METHOD_NOT_ALLOWED = "Method tidak diizinkan";
    static final String INTERNAL_ERROR = "Terjadi kesalahan pada server";

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final SecurityProperties securityProperties;

    public GlobalExceptionHandler(SecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<BaseResponseDTO<Object>> handleApi(ApiException ex) {
        return respond(ex.getStatus(), ex.getMessage(), ex.getData());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<BaseResponseDTO<Object>> handleInvalidBody(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return respond(HttpStatus.BAD_REQUEST, VALIDATION_FAILED, errors);
    }

    @ExceptionHandler({
        HandlerMethodValidationException.class,
        HttpMessageNotReadableException.class,
        MissingServletRequestParameterException.class,
        MissingRequestHeaderException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<BaseResponseDTO<Object>> handleBadRequest(Exception ex) {
        return respond(HttpStatus.BAD_REQUEST, INVALID_REQUEST, null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<BaseResponseDTO<Object>> handleNotFound(NoResourceFoundException ex) {
        return respond(HttpStatus.NOT_FOUND, NOT_FOUND, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<BaseResponseDTO<Object>> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return respond(HttpStatus.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<BaseResponseDTO<Object>> handleAccessDenied(AccessDeniedException ex) {
        return respond(HttpStatus.FORBIDDEN, securityProperties.forbiddenMessage(), null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<BaseResponseDTO<Object>> handleUnexpected(Exception ex) {
        LOG.error("Unhandled exception", ex);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR, null);
    }

    private static ResponseEntity<BaseResponseDTO<Object>> respond(HttpStatus status, String message, Object data) {
        return BaseResponseDTO.of(status, message, data).toResponseEntity();
    }
}
