package id.ac.ui.cs.apap.simbg5.client;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
 * @param circuitBreaker when to stop calling a failing service for a while
 */
@Validated
@ConfigurationProperties(prefix = "simbg.client")
public record ClientProperties(
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout,
        @NotEmpty Map<String, URI> services,
        @NotNull @Valid CircuitBreaker circuitBreaker) {

    /**
     * @param failureRateThreshold percentage of failed calls that opens the circuit
     * @param slidingWindowSize number of recent calls used to compute the failure rate
     * @param minimumNumberOfCalls calls needed before the failure rate is evaluated
     * @param waitDurationInOpenState how long calls fail fast (HTTP 503) before trying again
     */
    public record CircuitBreaker(
            @Min(1) @Max(100) float failureRateThreshold,
            @Min(1) int slidingWindowSize,
            @Min(1) int minimumNumberOfCalls,
            @NotNull Duration waitDurationInOpenState) {
    }
}
