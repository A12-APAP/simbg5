package id.ac.ui.cs.apap.simbg5.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class JsonAccessDeniedHandlerTest {

    @Test
    void writesTheFilterContractWithoutExposingAuthorizationDetails() throws Exception {
        var json = JsonMapper.builder().build();
        var response = new MockHttpServletResponse();
        var handler = new JsonAccessDeniedHandler(new BaseResponseWriter(json), "Akses ditolak");

        handler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("internal role detail"));

        assertThat(response.getStatus()).isEqualTo(403);
        var body = json.readTree(response.getContentAsByteArray());
        assertThat(body.path("status").asInt()).isEqualTo(403);
        assertThat(body.path("message").asString()).isEqualTo("Akses ditolak");
        assertThat(body.path("data").isNull()).isTrue();
    }
}
