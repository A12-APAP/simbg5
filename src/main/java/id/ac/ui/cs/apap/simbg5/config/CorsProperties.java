package id.ac.ui.cs.apap.simbg5.config;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Origins allowed to call this service from a browser (the unified Vue frontend).
 *
 * @param allowedOrigins e.g. {@code http://localhost:5173}
 */
@Validated
@ConfigurationProperties(prefix = "simbg.cors")
public record CorsProperties(@NotEmpty List<String> allowedOrigins) {
}
