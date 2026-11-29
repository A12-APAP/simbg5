package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.ClaimItemService;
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
    private BudgetService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;

    @Autowired
    private ClaimItemService claimItems;
    @MockitoBean
    private Mbg2Client mbg2;
    @MockitoBean
    private MaterialCatalog catalog;

    private String budgetId;
    private String componentId;

    @BeforeEach
    void createBudgetAndComponent() {
        when(mbg2.findSekolah(SCHOOL_ID))
                .thenReturn(Optional.of(new SchoolResponseDTO(SCHOOL_ID, "SD Satu", "SD", "Jalan A")));
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Test material", true)));
        budgetId = budgets.createBudget(new AddBudgetRequestDTO(SCHOOL_ID, DATE, DATE, BigDecimal.valueOf(100),
                BudgetStatus.AKTIF, null)).id();
        var request = new AddBudgetComponentRequestDTO(MATERIAL, BigDecimal.valueOf(100),
                BigDecimal.TEN, RateBasis.TOTAL, null);
        componentId = components.addBudgetComponent(budgetId, request).id();
    }

    @Test
    void deletionRecalculatesDraftAndReleasesCapacityForAnotherClaim() throws Exception {
        String claimId = newDraft();
        var removed = addItem(claimId, 60);
        var retained = addItem(claimId, 40);

        deleteItem(claimId, removed.id(), "ADMIN").andExpect(status().isOk());

        var draft = claims.getClaimById(ADMIN, claimId);
        assertThat(draft.totalClaim()).isEqualTo(40);
        assertThat(draft.items()).containsExactly(retained);
        String path = "/api/claim/" + claimId + "/item";
        String admin = JwtTestTokens.bearer("ADMIN");
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(retained.id()));
        mvc.perform(get(path + "/" + retained.id()).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.amount").value(40));
        mvc.perform(get(path + "/" + removed.id()).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNotFound());
        assertThat(addItem(newDraft(), 60).amount()).isEqualTo(60);
    }

    @Test
    void deletionOutsideDraftReturnsConflictAndPreservesClaim() throws Exception {
        String claimId = newDraft();
        var item = addItem(claimId, 60);
        var submitted =
                claims.changeStatus(ADMIN, claimId, new ChangeClaimStatusRequestDTO(ClaimStatus.DIAJUKAN, null));

        deleteItem(claimId, item.id(), "ADMIN").andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(claims.getClaimById(ADMIN, claimId)).isEqualTo(submitted);
    }

    @Test
    void deletionEnforcesClaimAndItemScopeWithoutChangingEitherClaim() throws Exception {
        String claimId = newDraft();
        var item = addItem(claimId, 60);
        var original = claims.getClaimById(ADMIN, claimId);
        var other = claims.getClaimById(ADMIN, newDraft());

        deleteItem(claimId, item.id(), "KEPALA_SPPG").andExpect(status().isNotFound());
        deleteItem(other.id(), item.id(), "ADMIN").andExpect(status().isNotFound());

        assertThat(claims.getClaimById(ADMIN, claimId)).isEqualTo(original);
        assertThat(claims.getClaimById(ADMIN, other.id())).isEqualTo(other);
    }

    private String newDraft() {
        return claims.createClaim(ADMIN, new AddClaimRequestDTO(budgetId, DATE, null)).id();
    }

    private ClaimItemResponseDTO addItem(String claimId, int amount) {
        return claimItems.addItem(ADMIN, claimId, new AddClaimItemRequestDTO(componentId, "Test item",
                BigDecimal.valueOf(amount), BigDecimal.ONE));
    }

    private ResultActions deleteItem(String claimId, String itemId, String role) throws Exception {
        return mvc.perform(delete("/api/claim/{id}/item/{itemId}", claimId, itemId)
                .header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer(role)));
    }
}
