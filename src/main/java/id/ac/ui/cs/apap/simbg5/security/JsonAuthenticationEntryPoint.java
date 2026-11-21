package id.ac.ui.cs.apap.simbg5.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * Answers missing, invalid or expired credentials with HTTP 401 in the base response format.
 */
public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final BaseResponseWriter writer;
    private final String message;

    public JsonAuthenticationEntryPoint(BaseResponseWriter writer, String message) {
        this.writer = writer;
        this.message = message;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        writer.write(response, HttpStatus.UNAUTHORIZED, message);
    }
}
