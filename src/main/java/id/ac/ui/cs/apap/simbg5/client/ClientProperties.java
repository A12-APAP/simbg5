package id.ac.ui.cs.apap.simbg5.client;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Settings for calls to other SIMBG services.
 *
 * @param connectTimeout maximum time to open a connection
 * @param readTimeout maximum time to wait for a response; a timeout is treated as "service unavailable"
 * @param services base URL per downstream service key (e.g. {@code mbg2 -> http://localhost:8082})
 */
@Validated
@ConfigurationProperties(prefix = "simbg.client")
public record ClientProperties(
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout,
        @NotEmpty Map<String, URI> services) {
}
