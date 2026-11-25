package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranRequest;
import id.ac.ui.cs.apap.simbg5.dto.BudgetComponentRequest;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos;
import id.ac.ui.cs.apap.simbg5.dto.SekolahResponse;
import id.ac.ui.cs.apap.simbg5.model.AnggaranStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.AnggaranService;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ClaimItemDeletionIT {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final String SCHOOL_ID = "SKL0001";
    private static final String MATERIAL = "test-material";
    private static final CurrentUser ADMIN = new CurrentUser("ADMIN-1", "admin", "Admin", Role.ADMIN, null);

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AnggaranService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;
    @MockitoBean
    private Mbg2Client mbg2;
    @MockitoBean
    private MaterialCatalog catalog;

    private String budgetId;
    private String componentId;

    @BeforeEach
    void createBudgetAndComponent() {
        when(mbg2.findSekolah(SCHOOL_ID))
                .thenReturn(Optional.of(new SekolahResponse(SCHOOL_ID, "SD Satu", "SD", "Jalan A")));
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Test material", true)));
        budgetId = budgets.create(new AnggaranRequest(SCHOOL_ID, DATE, DATE, BigDecimal.valueOf(100),
                AnggaranStatus.AKTIF, null)).id();
        componentId = components.create(budgetId, new BudgetComponentRequest(MATERIAL, BigDecimal.valueOf(100),
                BigDecimal.TEN, RateBasis.TOTAL, null)).id();
    }

    @Test
    void deletionRecalculatesDraftAndReleasesCapacityForAnotherClaim() throws Exception {
        String claimId = newDraft();
        var removed = addItem(claimId, 60);
        var retained = addItem(claimId, 40);

        deleteItem(claimId, removed.id(), "ADMIN").andExpect(status().isOk());

        var draft = claims.detail(ADMIN, claimId);
        assertThat(draft.totalClaim()).isEqualTo(40);
        assertThat(draft.items()).containsExactly(retained);
        assertThat(addItem(newDraft(), 60).amount()).isEqualTo(60);
    }

    @Test
    void deletionOutsideDraftReturnsConflictAndPreservesClaim() throws Exception {
        String claimId = newDraft();
        var item = addItem(claimId, 60);
        var submitted = claims.process(ADMIN, claimId, new ClaimDtos.StatusRequest(ClaimStatus.DIAJUKAN, null));

        deleteItem(claimId, item.id(), "ADMIN").andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(claims.detail(ADMIN, claimId)).isEqualTo(submitted);
    }

    @Test
    void deletionEnforcesClaimAndItemScopeWithoutChangingEitherClaim() throws Exception {
        String claimId = newDraft();
        var item = addItem(claimId, 60);
        var original = claims.detail(ADMIN, claimId);
        var other = claims.detail(ADMIN, newDraft());

        deleteItem(claimId, item.id(), "KEPALA_SPPG").andExpect(status().isNotFound());
        deleteItem(other.id(), item.id(), "ADMIN").andExpect(status().isNotFound());

        assertThat(claims.detail(ADMIN, claimId)).isEqualTo(original);
        assertThat(claims.detail(ADMIN, other.id())).isEqualTo(other);
    }

    private String newDraft() {
        return claims.create(ADMIN, new ClaimDtos.Create(budgetId, DATE, null)).id();
    }

    private ClaimDtos.Item addItem(String claimId, int amount) {
        return claims.addItem(ADMIN, claimId, new ClaimDtos.ItemRequest(componentId, "Test item",
                BigDecimal.valueOf(amount), BigDecimal.ONE));
    }

    private ResultActions deleteItem(String claimId, String itemId, String role) throws Exception {
        return mvc.perform(delete("/api/claim/{id}/item/{itemId}", claimId, itemId)
                .header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer(role)));
    }
}
