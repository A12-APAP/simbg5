package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import id.ac.ui.cs.apap.simbg5.observability.RequestIds;
import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;

class InternalApiClientFactoryTest {

    private static final String BASE_URL = "http://peer.invalid";

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    private InternalApiClientFactory factory() {
        return new InternalApiClientFactory(ClientTestSupport.properties(BASE_URL), ClientTestSupport.SECURITY);
    }

    @Test
    void rejectsUnknownService() {
        assertThatThrownBy(() -> factory().forService("missing")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reusesOneClientPerService() {
        InternalApiClientFactory factory = factory();

        assertThat(factory.forService("peer")).isSameAs(factory.forService("peer"));
    }

    @Test
    void sendsApiKeyAndForwardsRequestId() {
        var builder = factory().forService("peer").mutate();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/api/internal/ping"))
                .andExpect(header(ApiKeyAuthenticationFilter.HEADER, "shared-key"))
                .andExpect(header(RequestIds.HEADER, "req-123"))
                .andRespond(withSuccess("pong", MediaType.TEXT_PLAIN));
        MDC.put(RequestIds.MDC_KEY, "req-123");

        String body = builder.build().get().uri("/api/internal/ping").retrieve().body(String.class);

        assertThat(body).isEqualTo("pong");
        server.verify();
    }

    @Test
    void omitsRequestIdOutsideARequest() {
        MDC.remove(RequestIds.MDC_KEY);
        var builder = factory().forService("peer").mutate();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/x"))
                .andExpect(header(ApiKeyAuthenticationFilter.HEADER, "shared-key"))
                .andExpect(headerDoesNotExist(RequestIds.HEADER))
                .andRespond(withSuccess());

        builder.build().get().uri("/x").retrieve().toBodilessEntity();

        server.verify();
    }

    @Test
    void surfacesUnreachableServiceAsResourceAccessException() {
        var factory = new InternalApiClientFactory(ClientTestSupport.properties("http://localhost:1"),
                ClientTestSupport.SECURITY);

        assertThatThrownBy(() -> factory.forService("peer").get().uri("/x").retrieve().body(String.class))
                .isInstanceOf(ResourceAccessException.class);
    }
}
