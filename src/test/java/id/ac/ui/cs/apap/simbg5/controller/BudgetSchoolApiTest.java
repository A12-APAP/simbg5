package id.ac.ui.cs.apap.simbg5.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg3Client;
import id.ac.ui.cs.apap.simbg5.config.CorsProperties;
import id.ac.ui.cs.apap.simbg5.config.JwtConfig;
import id.ac.ui.cs.apap.simbg5.config.SecurityConfig;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.config.WebConfig;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.BaseResponseWriter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import id.ac.ui.cs.apap.simbg5.service.BudgetServiceImpl;
import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import id.ac.ui.cs.apap.simbg5.query.school.SchoolServiceImpl;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({BudgetController.class, SchoolController.class})
@Import({SecurityConfig.class, JwtConfig.class, WebConfig.class, BaseResponseWriter.class,
        BudgetServiceImpl.class, SchoolServiceImpl.class, SchoolScope.class, TimeConfig.class})
@EnableConfigurationProperties({SecurityProperties.class, CorsProperties.class})
@ActiveProfiles("test")
class BudgetSchoolApiTest {

    private static final String BUDGET = "/api/anggaran";
    private static final String SCHOOL = "/api/sekolah";
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String ADMIN = JwtTestTokens.bearer("ADMIN");
    private static final String COORDINATOR = JwtTestTokens.bearer("KOORDINATOR_BGN");
    private static final String HEAD = JwtTestTokens.bearer("KEPALA_SPPG");
    private static final String OTHER = JwtTestTokens.bearer("AHLI_GIZI");
    private static final SchoolResponseDTO SEED = new SchoolResponseDTO("SKL0001", "SD Satu", "SD", "Jalan Merdeka");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InvoicePaymentRepository payments;

    @MockitoBean
    private Mbg2Client mbg2;

    @MockitoBean
    private Mbg3Client mbg3;

    @MockitoBean
    private BudgetRepository budgets;

    @MockitoBean
    private BudgetComponentRepository components;

    @MockitoBean
    private SequenceIdGenerator ids;

    @Test
    void requiresJwtAndRestrictsBudgetManagementToConfirmedRoles() throws Exception {
        mvc.perform(get(SCHOOL)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mvc.perform(get(SCHOOL + "/" + SEED.id()).header(AUTH, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(SCHOOL).header(AUTH, OTHER)).andExpect(status().isForbidden());
        mvc.perform(get(SCHOOL + "/" + SEED.id()).header(AUTH, OTHER)).andExpect(status().isForbidden());
        mvc.perform(get(BUDGET)).andExpect(status().isUnauthorized());
        mvc.perform(get(BUDGET).header(AUTH, HEAD)).andExpect(status().isForbidden());
        mvc.perform(get(BUDGET + "/ANG0001").header(AUTH, HEAD)).andExpect(status().isForbidden());
        mvc.perform(post(BUDGET).header(AUTH, HEAD).contentType(MediaType.APPLICATION_JSON).content(body("1")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(mbg2, mbg3, budgets, ids);
    }

    @Test
    void restrictsSchoolReadsToTheHeadKitchenAssignments() throws Exception {
        var otherSchool = new SchoolResponseDTO("SKL0002", "SD Dua", "SD", "Jalan Raya");
        when(mbg3.listSchoolIds(JwtTestTokens.DAPUR_ID)).thenReturn(Set.of(SEED.id(), "SKL9999"));
        when(mbg2.listSekolah()).thenReturn(List.of(SEED, otherSchool));
        when(mbg2.findSekolah(SEED.id())).thenReturn(Optional.of(SEED));

        mvc.perform(get(SCHOOL).header(AUTH, HEAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(SEED.id()));
        mvc.perform(get(SCHOOL + "/" + SEED.id()).header(AUTH, HEAD))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(SEED.id()));
        mvc.perform(get(SCHOOL + "/" + otherSchool.id()).header(AUTH, HEAD)).andExpect(status().isForbidden());
        mvc.perform(get(SCHOOL + "/SKL9999").header(AUTH, HEAD)).andExpect(status().isNotFound());
    }

    @Test
    void neverFallsBackToGlobalSchoolAccessWhenTheKitchenScopeIsUnknown() throws Exception {
        var noKitchen = JwtTestTokens.claims("KEPALA_SPPG");
        noKitchen.remove("dapurId");
        mvc.perform(get(SCHOOL).header(AUTH, JwtTestTokens.bearer(noKitchen))).andExpect(status().isForbidden());
        when(mbg3.listSchoolIds(JwtTestTokens.DAPUR_ID)).thenReturn(Set.of())
                .thenThrow(new ServiceUnavailableException("Timeout"));
        mvc.perform(get(SCHOOL).header(AUTH, HEAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(SCHOOL + "/" + SEED.id()).header(AUTH, HEAD)).andExpect(status().isServiceUnavailable());
        verifyNoInteractions(mbg2);
    }

    @Test
    void servesSchoolListAndDetailWithEnvelope() throws Exception {
        when(mbg2.listSekolah()).thenReturn(List.of(SEED));
        when(mbg2.findSekolah(SEED.id())).thenReturn(Optional.of(SEED));
        mvc.perform(get(SCHOOL).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.timestamp").value(org.hamcrest.Matchers.endsWith("+07:00")))
                .andExpect(jsonPath("$.data[0].id").value(SEED.id()))
                .andExpect(jsonPath("$.data[0].nama").value(SEED.nama()));
        mvc.perform(get(SCHOOL + "/" + SEED.id()).header(AUTH, COORDINATOR)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.educationLevel").value("SD"))
                .andExpect(jsonPath("$.data.address").value(SEED.address()));
    }

    @Test
    void reportsMissingAndUnavailableSchoolsAndHandlesEmptyList() throws Exception {
        when(mbg2.listSekolah()).thenReturn(List.of()).thenThrow(new ServiceUnavailableException("Timeout"));
        mvc.perform(get(SCHOOL).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(SCHOOL).header(AUTH, ADMIN)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
        mvc.perform(get(SCHOOL + "/SKL9999").header(AUTH, ADMIN)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.1", "9223372036854775808"})
    void rejectsInvalidRupiahWithoutCallingTheProvider(String amount) throws Exception {
        mvc.perform(post(BUDGET).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON).content(body(amount)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(budgets, ids, mbg2);
    }

    @Test
    void emptyBudgetResourcesDoNotCallMbg2() throws Exception {
        mvc.perform(get(BUDGET).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(BUDGET + "/ANG9999").header(AUTH, COORDINATOR)).andExpect(status().isNotFound());
        verifyNoInteractions(mbg2);
    }

    @Test
    void createsExactBudgetWithSystemMetadataAndZeroAllocation() throws Exception {
        when(mbg2.findSekolah(SEED.id())).thenReturn(Optional.of(SEED));
        when(ids.next("ANG", "anggaran_id_seq")).thenReturn("ANG0001");
        when(budgets.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        mvc.perform(post(BUDGET).header(AUTH, COORDINATOR).contentType(MediaType.APPLICATION_JSON)
                        .content(body("9223372036854775807")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.data.id").value("ANG0001"))
                .andExpect(jsonPath("$.data.namaSekolah").value(SEED.nama()))
                .andExpect(jsonPath("$.data.totalAnggaran").value(Long.MAX_VALUE))
                .andExpect(jsonPath("$.data.totalAllocated").value(0))
                .andExpect(jsonPath("$.data.remainingAmount").value(Long.MAX_VALUE))
                .andExpect(jsonPath("$.data.createdAt").value(org.hamcrest.Matchers.endsWith("+07:00")))
                .andExpect(jsonPath("$.data.updatedAt").value(org.hamcrest.Matchers.endsWith("+07:00")));
    }

    private static String body(String amount) {
        return """
                {"sekolahId":"SKL0001","startPeriod":"2026-11-01","endPeriod":"2026-11-01",
                "totalAnggaran":%s,"status":"AKTIF"}
                """.formatted(amount);
    }
}
