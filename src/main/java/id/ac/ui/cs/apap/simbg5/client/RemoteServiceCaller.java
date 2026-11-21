package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Single entry point for calls to other SIMBG services.
 * <ul>
 *   <li>Connection errors, timeouts and 5xx answers become HTTP 503 with the given message.</li>
 *   <li>A circuit breaker per service: after repeated failures calls fail fast with 503 instead of
 *       waiting for the timeout, then the service is tried again after a pause.</li>
 *   <li>4xx answers (e.g. 404) are rethrown untouched and do not count as failures.</li>
 * </ul>
 * Example: {@code caller.call("mbg2", "Layanan sekolah tidak tersedia",
 * client -> client.get().uri("/api/internal/sekolah/{id}", id).retrieve().body(SekolahResponse.class))}.
 */
@Component
public class RemoteServiceCaller {

    private final InternalApiClientFactory clientFactory;
    private final CircuitBreakerRegistry circuitBreakers;

    public RemoteServiceCaller(InternalApiClientFactory clientFactory, ClientProperties properties) {
        this.clientFactory = clientFactory;
        ClientProperties.CircuitBreaker settings = properties.circuitBreaker();
        this.circuitBreakers = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .failureRateThreshold(settings.failureRateThreshold())
                .slidingWindowSize(settings.slidingWindowSize())
                .minimumNumberOfCalls(settings.minimumNumberOfCalls())
                .waitDurationInOpenState(settings.waitDurationInOpenState())
                .recordExceptions(ResourceAccessException.class, HttpServerErrorException.class)
                .build());
    }

    public <T> T call(String serviceKey, String unavailableMessage, Function<RestClient, T> request) {
        RestClient client = clientFactory.forService(serviceKey);
        CircuitBreaker circuitBreaker = circuitBreakers.circuitBreaker(serviceKey);
        try {
            return circuitBreaker.executeSupplier(() -> request.apply(client));
        } catch (CallNotPermittedException | ResourceAccessException | HttpServerErrorException ex) {
            throw new ServiceUnavailableException(unavailableMessage, ex);
        }
    }

    CircuitBreaker.State state(String serviceKey) {
        return circuitBreakers.circuitBreaker(serviceKey).getState();
    }
}
