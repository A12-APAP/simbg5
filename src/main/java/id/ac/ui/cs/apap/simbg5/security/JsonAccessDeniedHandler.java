package id.ac.ui.cs.apap.simbg5.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Answers authenticated requests with a disallowed role with HTTP 403 in the base response format.
 */
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final BaseResponseWriter writer;
    private final String message;

    public JsonAccessDeniedHandler(BaseResponseWriter writer, String message) {
        this.writer = writer;
        this.message = message;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        writer.write(response, HttpStatus.FORBIDDEN, message);
    }
}
