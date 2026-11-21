package id.ac.ui.cs.apap.simbg5.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.observability.RequestIds;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import id.ac.ui.cs.apap.simbg5.support.WebMvcSliceTest;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcSliceTest
class PublicApiSecurityTest {

    private static final String UNAUTHORIZED = "Unauthorized. silakan login terlebih dahulu";
    private static final String FORBIDDEN = "Anda tidak memiliki akses ke resource ini.";
    private static final String TIMESTAMP = "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}\\+07:00$";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsRequestWithoutToken() throws Exception {
        mockMvc.perform(get("/api/test/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(UNAUTHORIZED))
                .andExpect(jsonPath("$.timestamp").value(org.hamcrest.Matchers.matchesPattern(TIMESTAMP)))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(header().exists(RequestIds.HEADER));
    }

    @Test
    void rejectsMalformedToken() throws Exception {
        mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(UNAUTHORIZED));
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        String token = JwtTestTokens.token(
                JwtTestTokens.claims("ADMIN"), Instant.now().minusSeconds(3600), JwtTestTokens.SECRET);
        mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() throws Exception {
        String token = JwtTestTokens.token(JwtTestTokens.claims("ADMIN"), Instant.now().plusSeconds(600),
                "another-secret-that-is-at-least-32-characters");
        mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resolvesCurrentUserFromValidToken() throws Exception {
        mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("AHLI_GIZI")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").value("Success"))
                .andExpect(jsonPath("$.data.id").value(JwtTestTokens.USER_ID))
                .andExpect(jsonPath("$.data.role").value("AHLI_GIZI"))
                .andExpect(jsonPath("$.data.dapurId").value(JwtTestTokens.DAPUR_ID));
    }

    @Test
    void forbidsRoleThatIsNotAllowed() throws Exception {
        mockMvc.perform(get("/api/test/admin").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("AHLI_GIZI")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(FORBIDDEN));
    }

    @Test
    void allowsRoleThatIsAllowed() throws Exception {
        mockMvc.perform(get("/api/test/admin").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("admin"));
    }

    @Test
    void forbidsTokenWithUnknownRole() throws Exception {
        Map<String, Object> claims = JwtTestTokens.claims("HACKER");
        mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer(claims)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void answersCorsPreflightFromFrontend() throws Exception {
        mockMvc.perform(options("/api/test/me")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }
}
