package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Boots the whole service against a real PostgreSQL and checks the cross-cutting wiring.
 */
@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ApplicationIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void refusesToReuseInvoiceNumbersAfterReachingAnnualCapacity() {
        jdbcTemplate.update("insert into invoice_number_counter values (?, ?)", 9998, 9998);
        var numbers = new id.ac.ui.cs.apap.simbg5.repository.numbering.InvoiceNumberRepository(jdbcTemplate);
        assertThat(numbers.nextInvoiceNumber(9998)).isEqualTo("INV-MBG-9998-9999");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> numbers.nextInvoiceNumber(9998))
                .isInstanceOf(id.ac.ui.cs.apap.simbg5.exception.ConflictException.class);
        assertThat(jdbcTemplate.queryForObject(
                "select last_number from invoice_number_counter where invoice_year = ?", Integer.class, 9998))
                .isEqualTo(9999);
    }

    @Test
    void connectsToPostgresAndRunsFlyway() {
        assertThat(jdbcTemplate.queryForObject("select version()", String.class)).contains("PostgreSQL");
    }

    @Test
    void exposesHealthWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void protectsPublicApiWithJwt() throws Exception {
        mockMvc.perform(get("/api/anything"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/anything").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void protectsInternalApiWithApiKey() throws Exception {
        mockMvc.perform(get("/api/internal/anything"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Unauthorized"));
        mockMvc.perform(get("/api/internal/anything")
                        .header(ApiKeyAuthenticationFilter.HEADER, JwtTestTokens.API_KEY))
                .andExpect(status().isNotFound());
    }
}
