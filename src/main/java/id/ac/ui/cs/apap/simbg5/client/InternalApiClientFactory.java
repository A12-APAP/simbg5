package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.observability.RequestIds;
import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.MDC;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Provides one shared {@link RestClient} per downstream service for its {@code /api/internal/**} endpoints.
 * Clients are created once and reused; each sends {@code X-API-KEY}, forwards {@code X-Request-Id} and
 * uses the configured timeouts. Prefer {@link RemoteServiceCaller}, which adds the circuit breaker.
 */
@Component
public class InternalApiClientFactory {

    private final ClientProperties clientProperties;
    private final SecurityProperties securityProperties;
    private final JdkClientHttpRequestFactory requestFactory;
    private final ConcurrentMap<String, RestClient> clients = new ConcurrentHashMap<>();

    public InternalApiClientFactory(ClientProperties clientProperties, SecurityProperties securityProperties) {
        this.clientProperties = clientProperties;
        this.securityProperties = securityProperties;
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(clientProperties.connectTimeout()).build();
        this.requestFactory = new JdkClientHttpRequestFactory(httpClient);
        this.requestFactory.setReadTimeout(clientProperties.readTimeout());
    }

    public RestClient forService(String serviceKey) {
        return clients.computeIfAbsent(serviceKey, this::create);
    }

    private RestClient create(String serviceKey) {
        URI baseUrl = clientProperties.services().get(serviceKey);
        if (baseUrl == null) {
            throw new IllegalArgumentException("Unknown downstream service: " + serviceKey);
        }
        return RestClient.builder()
                .baseUrl(baseUrl.toString())
                .requestFactory(requestFactory)
                .defaultHeader(ApiKeyAuthenticationFilter.HEADER, securityProperties.apiKey())
                .requestInterceptor(forwardRequestId())
                .build();
    }

    private static ClientHttpRequestInterceptor forwardRequestId() {
        return (request, body, execution) -> {
            String requestId = MDC.get(RequestIds.MDC_KEY);
            if (requestId != null) {
                request.getHeaders().set(RequestIds.HEADER, requestId);
            }
            return execution.execute(request, body);
        };
    }
}
