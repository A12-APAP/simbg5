package id.ac.ui.cs.apap.simbg5.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import id.ac.ui.cs.apap.simbg5.support.WebMvcSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcSliceTest
class InternalApiSecurityTest {

    private static final String PING = "/api/internal/test/ping";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsMissingApiKey() throws Exception {
        mockMvc.perform(get(PING))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Unauthorized"));
    }

    @Test
    void rejectsWrongApiKey() throws Exception {
        mockMvc.perform(get(PING).header(ApiKeyAuthenticationFilter.HEADER, "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsJwtInsteadOfApiKey() throws Exception {
        mockMvc.perform(get(PING).header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("ADMIN")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsValidApiKey() throws Exception {
        mockMvc.perform(get(PING).header(ApiKeyAuthenticationFilter.HEADER, JwtTestTokens.API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("pong"));
    }
}
