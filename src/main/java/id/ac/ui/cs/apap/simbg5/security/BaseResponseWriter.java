package id.ac.ui.cs.apap.simbg5.security;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Writes a {@link BaseResponseDTO} from places that run before Spring MVC (security filters).
 */
@Component
public class BaseResponseWriter {

    private final ObjectMapper objectMapper;

    public BaseResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), BaseResponseDTO.of(status, message, null));
    }
}
