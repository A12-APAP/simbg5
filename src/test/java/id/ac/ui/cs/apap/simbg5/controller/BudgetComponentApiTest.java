package id.ac.ui.cs.apap.simbg5.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.config.CorsProperties;
import id.ac.ui.cs.apap.simbg5.config.JwtConfig;
import id.ac.ui.cs.apap.simbg5.config.SecurityConfig;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.config.WebConfig;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.BaseResponseWriter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentServiceImpl;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

@WebMvcTest(BudgetComponentController.class)
@Import({SecurityConfig.class, JwtConfig.class, WebConfig.class, BaseResponseWriter.class,
        BudgetComponentServiceImpl.class, TimeConfig.class})
@EnableConfigurationProperties({SecurityProperties.class, CorsProperties.class})
@ActiveProfiles("test")
class BudgetComponentApiTest {

    private static final String PATH = "/api/anggaran/ANG0001/komponen";
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String ADMIN = JwtTestTokens.bearer("ADMIN");
    private static final String COORDINATOR = JwtTestTokens.bearer("KOORDINATOR_BGN");
    private static final String HEAD = JwtTestTokens.bearer("KEPALA_SPPG");
    private static final String BODY = """
            {"materialId":"test-material","allocatedAmount":1,"maxRate":0,"rateBasis":"TOTAL"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BudgetService budgetService;

    @MockitoBean
    private ClaimItemRepository claimItems;

    @MockitoBean
    private BudgetRepository budgets;

    @MockitoBean
    private BudgetComponentRepository components;

    @MockitoBean
    private SequenceIdGenerator ids;

    @MockitoBean
    private PlatformTransactionManager transactions;

    @MockitoBean
    private SchoolScope schoolScope;

    @Test
    void restrictsReadsAndWritesToConfirmedRoles() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mvc.perform(get(PATH).header(AUTH, JwtTestTokens.bearer("AHLI_GIZI")))
                .andExpect(status().isForbidden());
        mvc.perform(get(PATH).header(AUTH, HEAD)).andExpect(status().isForbidden());
        mvc.perform(get(PATH + "/BGC0001").header(AUTH, HEAD)).andExpect(status().isForbidden());
        mvc.perform(post(PATH).header(AUTH, HEAD).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        mvc.perform(put(PATH + "/BGC0001").header(AUTH, HEAD).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(budgets, components, ids, transactions, schoolScope);
    }

    @Test
    void returnsEmptyListAndDoesNotExposeComponentsUnderWrongParent() throws Exception {
        mvc.perform(get(PATH).header(AUTH, ADMIN)).andExpect(status().isNotFound());
        when(budgets.existsById("ANG0001")).thenReturn(true);
        mvc.perform(get(PATH).header(AUTH, COORDINATOR)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(PATH + "/BGC0001").header(AUTH, ADMIN)).andExpect(status().isNotFound());
        mvc.perform(put(PATH + "/BGC0001").header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void validWriteRequestsFailClosedWithoutProductionCatalog() throws Exception {
        when(budgets.existsById("ANG0001")).thenReturn(true);
        when(components.existsByIdAndBudget_Id("BGC0001", "ANG0001")).thenReturn(true);
        mvc.perform(post(PATH).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
        mvc.perform(put(PATH + "/BGC0001").header(AUTH, COORDINATOR)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable());
        verifyNoInteractions(ids, transactions);
    }

    @Test
    void rejectsUnknownBasisAndMissingRate() throws Exception {
        mvc.perform(post(PATH).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"TOTAL\"", "\"PER_PORTION\"")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"maxRate\":0,", "")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"TOTAL\"", "0")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(budgets, components, ids, transactions, schoolScope);
    }
}
