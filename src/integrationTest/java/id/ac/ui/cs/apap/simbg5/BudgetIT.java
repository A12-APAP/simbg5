package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class BudgetIT {

    private static final String URL = "/api/anggaran";
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String ADMIN = JwtTestTokens.bearer("ADMIN");
    private static final String CREATE = """
            {"sekolahId":"SKL0001","startPeriod":"2026-11-01","endPeriod":"2026-11-01",
            "totalAnggaran":9223372036854775807,"status":"AKTIF","description":"Anggaran sekolah"}
            """;
    private static final SchoolResponseDTO SCHOOL = new SchoolResponseDTO("SKL0001", "SD Satu", "SD", "Jalan A");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BudgetRepository budgets;

    @MockitoBean
    private Mbg2Client mbg2;

    @Test
    void persistsBudgetAndReadsItBackWithExactRupiah() throws Exception {
        when(mbg2.findSekolah(SCHOOL.id())).thenReturn(Optional.of(SCHOOL));
        when(mbg2.listSekolah()).thenReturn(List.of(SCHOOL));
        long before = budgets.count();
        create(CREATE).andExpect(status().isCreated());

        var stored = budgets.findAll().getFirst();
        assertThat(stored.getId()).matches("ANG[0-9]{4,}");
        assertThat(stored.getSchoolId()).isEqualTo(SCHOOL.id());
        assertThat(stored.getCreatedAt()).isEqualTo(stored.getUpdatedAt());
        assertThat(stored.getTotalBudget()).isEqualTo(Long.MAX_VALUE);
        assertThat(budgets.count()).isEqualTo(before + 1);

        mvc.perform(get(URL).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].namaSekolah").value(SCHOOL.nama()));
        mvc.perform(get(URL + "/" + stored.getId()).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sekolahId").value(SCHOOL.id()))
                .andExpect(jsonPath("$.data.totalAllocated").value(0))
                .andExpect(jsonPath("$.data.remainingAmount").value(Long.MAX_VALUE))
                .andExpect(jsonPath("$.data.description").value("Anggaran sekolah"));
    }

    @Test
    void invalidDatesMissingSchoolAndUnavailableSchoolLeaveNoRows() throws Exception {
        long before = budgets.count();
        create(CREATE.replace("\"endPeriod\":\"2026-11-01\"", "\"endPeriod\":\"2026-10-31\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        create(CREATE).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
        when(mbg2.findSekolah(SCHOOL.id())).thenThrow(new ServiceUnavailableException("Timeout"));
        create(CREATE).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
        assertThat(budgets.count()).isEqualTo(before);
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post(URL).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
