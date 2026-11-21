package id.ac.ui.cs.apap.simbg5.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    private String run(String incoming, MockHttpServletResponse response) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/x");
        if (incoming != null) {
            request.addHeader(RequestIds.HEADER, incoming);
        }
        AtomicReference<String> seenInChain = new AtomicReference<>();
        filter.doFilter(request, response, (req, res) -> seenInChain.set(MDC.get(RequestIds.MDC_KEY)));
        return seenInChain.get();
    }

    @Test
    void keepsAWellFormedIncomingId() throws Exception {
        var response = new MockHttpServletResponse();

        assertThat(run("abc-123", response)).isEqualTo("abc-123");
        assertThat(response.getHeader(RequestIds.HEADER)).isEqualTo("abc-123");
        assertThat(MDC.get(RequestIds.MDC_KEY)).isNull();
    }

    @Test
    void generatesAnIdWhenMissingOrUnsafe() throws Exception {
        var response = new MockHttpServletResponse();
        String generated = run(null, response);

        assertThat(generated).hasSize(36).isEqualTo(response.getHeader(RequestIds.HEADER));
        assertThat(run("bad id\n<script>", new MockHttpServletResponse())).doesNotContain(" ").hasSize(36);
    }
}
