package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.observability.RequestIds;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Cross-cutting features against a real PostgreSQL: API docs, request IDs and sequence-based IDs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PlatformFeaturesIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SequenceIdGenerator idGenerator;

    @Test
    void servesOpenApiGroupsWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("simbg5 API"));
        mockMvc.perform(get("/v3/api-docs/internal")).andExpect(status().isOk());
    }

    @Test
    void echoesTheCallersRequestId() throws Exception {
        mockMvc.perform(get("/api/anything").header(RequestIds.HEADER, "it-trace-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(RequestIds.HEADER, "it-trace-1"));
    }

    @Test
    void generatesSequentialPrefixedIds() {
        jdbcTemplate.execute("create sequence if not exists it_sample_id_seq");

        String first = idGenerator.next("SKL", "it_sample_id_seq");
        String second = idGenerator.next("SKL", "it_sample_id_seq");

        assertThat(first).matches("SKL\\d{4}");
        assertThat(Integer.parseInt(second.substring(3))).isEqualTo(Integer.parseInt(first.substring(3)) + 1);
    }
}
