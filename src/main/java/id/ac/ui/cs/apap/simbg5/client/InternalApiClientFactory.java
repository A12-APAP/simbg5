package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.net.URI;
import java.net.http.HttpClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Builds {@link RestClient}s for the {@code /api/internal/**} endpoints of other SIMBG services.
 * Every client sends {@code X-API-KEY} and uses the configured connect and read timeouts.
 *
 * <p>Typical use: a {@code XxxClient} interface (mocked in unit tests) with a {@code RestXxxClient}
 * implementation that calls {@code factory.forService("mbg2")} and wraps calls in {@link RemoteCalls}.
 */
@Component
public class InternalApiClientFactory {

    private final ClientProperties clientProperties;
    private final SecurityProperties securityProperties;

    public InternalApiClientFactory(ClientProperties clientProperties, SecurityProperties securityProperties) {
        this.clientProperties = clientProperties;
        this.securityProperties = securityProperties;
    }

    public RestClient forService(String serviceKey) {
        URI baseUrl = clientProperties.services().get(serviceKey);
        if (baseUrl == null) {
            throw new IllegalArgumentException("Unknown downstream service: " + serviceKey);
        }
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(clientProperties.connectTimeout())
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(clientProperties.readTimeout());
        return RestClient.builder()
                .baseUrl(baseUrl.toString())
                .requestFactory(requestFactory)
                .defaultHeader(ApiKeyAuthenticationFilter.HEADER, securityProperties.apiKey())
                .build();
    }
}
