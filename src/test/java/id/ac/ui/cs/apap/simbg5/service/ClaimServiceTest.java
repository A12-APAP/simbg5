package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg3Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.UpdateClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimItem;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimRepository;
import id.ac.ui.cs.apap.simbg5.repository.ledger.ClaimStatusLogRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class ClaimServiceTest {

    private static final LocalDate DATE = LocalDate.parse("2026-11-26");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-26T08:00:00+07:00");
    private static final CurrentUser ADMIN = new CurrentUser("ADM1", "admin", "Admin", Role.ADMIN, null);
    private static final CurrentUser HEAD =
            new CurrentUser("H1", "head", "Kepala", Role.KEPALA_SPPG, "DPR1");
    private static final CurrentUser COORDINATOR =
            new CurrentUser("K1", "coord", "Koordinator", Role.KOORDINATOR_BGN, null);
    private static final String CLAIM = "CLM0001";
    private static final String ITEM = "CLI0001";
    private static final String BUDGET = "ANG0001";
    private static final String COMPONENT = "BGC0001";

    private final ClaimRepository claims = mock(ClaimRepository.class);
    private final ClaimItemRepository items = mock(ClaimItemRepository.class);
    private final ClaimStatusLogRepository history = mock(ClaimStatusLogRepository.class);
    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final BudgetComponentRepository components = mock(BudgetComponentRepository.class);
    private final SequenceIdGenerator ids = mock(SequenceIdGenerator.class);
    private final Mbg3Client mbg3 = mock(Mbg3Client.class);
    private final SchoolScope schoolScope = new SchoolScope(mbg3);
    private final Clock clock = Clock.fixed(NOW.toInstant(), NOW.getOffset());
    private final BudgetService budgetService =
            new BudgetServiceImpl(budgets, components, ids, mock(Mbg2Client.class),
                    clock, schoolScope, mock(InvoicePaymentRepository.class));
    private final BudgetComponentService componentService =
            new BudgetComponentServiceImpl(budgets, components, ids, Optional.empty(), items, clock,
                    mock(PlatformTransactionManager.class), budgetService);
    private final ClaimService service = new ClaimServiceImpl(claims, items, history, budgetService, ids,
            componentService, clock, schoolScope, mock(Mbg4Client.class));
    private final ClaimItemService claimItems = new ClaimItemServiceImpl(items, service, ids, componentService, clock);
    private final Budget budget = new Budget(BUDGET, "SKL1", DATE, DATE, 100, BudgetStatus.AKTIF, null, NOW);
    private final Claim stored = new Claim(CLAIM, BUDGET, DATE, "notes", ADMIN.id(), NOW);

    @BeforeEach
    void configurePersistence() {
        var component = new BudgetComponent(COMPONENT, budget, NOW);
        component.update("test-material", "Test", 100, 10, RateBasis.TOTAL, null, NOW);
        when(budgets.findByIdForUpdate(BUDGET)).thenReturn(Optional.of(budget));
        when(budgets.findSchoolId(BUDGET)).thenReturn(Optional.of(budget.getSchoolId()));
        when(components.findByIdAndBudget_Id(COMPONENT, BUDGET)).thenReturn(Optional.of(component));
        when(claims.findBudgetId(CLAIM)).thenReturn(Optional.of(BUDGET));
        when(claims.findById(CLAIM)).thenReturn(Optional.of(stored));
        when(ids.next("CLM", "claim_id_seq")).thenReturn(CLAIM);
        when(ids.next("CLI", "claim_item_id_seq")).thenReturn(ITEM);
        when(claims.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(items.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(items.usage(eq(COMPONENT), anyString(), anyString(), eq(ClaimStatus.RESERVING)))
                .thenReturn(mock(ClaimItemRepository.Usage.class));
    }

    @Test
    void createsAnEmptyDraftWithJwtActorAndRejectsInvalidRequests() {
        var result = service.createClaim(ADMIN, new AddClaimRequestDTO(BUDGET, DATE, null));
        assertThat(result.totalClaim()).isZero();
        assertThat(result.items()).isEmpty();
        assertThat(result.submittedBy()).isEqualTo(ADMIN.id());
        assertThat(result.submittedAt()).isNull();
        assertThat(result.status()).isEqualTo(ClaimStatus.DRAFT);
        assertThatThrownBy(() -> service.createClaim(ADMIN, new AddClaimRequestDTO("missing", DATE, null)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.createClaim(ADMIN, new AddClaimRequestDTO(BUDGET, DATE.plusDays(1), null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.createClaim(HEAD, new AddClaimRequestDTO(BUDGET, DATE, null)))
                .isInstanceOf(ForbiddenException.class);
        when(mbg3.listSchoolIds(HEAD.dapurId())).thenReturn(Set.of(budget.getSchoolId()));
        var scoped = service.createClaim(HEAD, new AddClaimRequestDTO(BUDGET, DATE, null));
        assertThat(scoped.submittedBy()).isEqualTo(HEAD.id());
        assertThat(scoped.status()).isEqualTo(ClaimStatus.DRAFT);
    }

    @Test
    void preservesClaimScopeAndRecalculatesDraftEditsAndDeletion() {
        when(claims.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(stored));
        assertThat(service.getAllClaims(COORDINATOR)).hasSize(1);
        assertThat(service.getAllClaims(HEAD)).isEmpty();
        when(mbg3.listSchoolIds(HEAD.dapurId())).thenReturn(Set.of("SKL1"));
        assertThat(service.getAllClaims(HEAD)).isEmpty();
        verify(claims).findScopedClaims(HEAD.id(), Set.of("SKL1"));
        assertThatThrownBy(() -> service.getClaimById(HEAD, CLAIM)).isInstanceOf(NotFoundException.class);
        assertThat(service.updateClaim(ADMIN, CLAIM, new UpdateClaimRequestDTO(DATE, "updated")).description())
                .isEqualTo("updated");
        assertThatThrownBy(() -> claimItems.addItem(ADMIN, CLAIM, item("other")))
                .isInstanceOf(BadRequestException.class);
        assertThat(claimItems.addItem(ADMIN, CLAIM, item(COMPONENT)).amount()).isEqualTo(20);
        var old = new ClaimItem(ITEM, stored);
        old.edit(COMPONENT, "Original", 2, 10, 20);
        when(items.findByIdAndClaimId(ITEM, CLAIM)).thenReturn(Optional.of(old));
        claimItems.updateItem(ADMIN, CLAIM, ITEM, new AddClaimItemRequestDTO(COMPONENT, "Changed",
                BigDecimal.valueOf(3), BigDecimal.TEN));
        assertThat(service.getClaimById(ADMIN, CLAIM).totalClaim()).isEqualTo(30);
        assertThatThrownBy(() -> claimItems.updateItem(ADMIN, CLAIM, "missing", item(COMPONENT)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> claimItems.deleteItem(ADMIN, CLAIM, "missing")).isInstanceOf(NotFoundException.class);
        claimItems.deleteItem(ADMIN, CLAIM, ITEM);
        verify(items).delete(old);
        assertThat(service.getClaimById(ADMIN, CLAIM).totalClaim()).isZero();
    }

    @Test
    void requiresItemsForSubmissionAndVerificationForApproval() {
        assertThatThrownBy(() -> transition(ClaimStatus.DIAJUKAN)).isInstanceOf(BadRequestException.class);
        configureClaimItem();
        var submitted = transition(ClaimStatus.DIAJUKAN);
        assertThat(submitted.status()).isEqualTo(ClaimStatus.DIAJUKAN);
        assertThat(submitted.submittedAt()).isEqualTo(NOW);
        var request = new ChangeClaimStatusRequestDTO(ClaimStatus.DISETUJUI, null);
        assertThatThrownBy(() -> service.changeStatus(COORDINATOR, CLAIM, request))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.changeStatus(COORDINATOR, CLAIM,
                new ChangeClaimStatusRequestDTO(ClaimStatus.DITOLAK, "Reason"))).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.updateClaim(ADMIN, CLAIM, new UpdateClaimRequestDTO(DATE, null)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> claimItems.addItem(ADMIN, CLAIM, item(COMPONENT)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> claimItems.updateItem(ADMIN, CLAIM, ITEM, item(COMPONENT)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> claimItems.deleteItem(ADMIN, CLAIM, ITEM)).isInstanceOf(ConflictException.class);
        transition(ClaimStatus.DIVERIFIKASI);
        assertThatThrownBy(() -> transition(ClaimStatus.DIBATALKAN)).isInstanceOf(ConflictException.class);
        var result = service.changeStatus(COORDINATOR, CLAIM, request);
        assertThat(result.approvedBy()).isEqualTo(COORDINATOR.id());
        assertThat(result.approvedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> service.changeStatus(COORDINATOR, CLAIM, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void requiresReasonAndClearsOnlyTheActiveReasonOnReopen() {
        configureClaimItem();
        transition(ClaimStatus.DIAJUKAN);
        transition(ClaimStatus.DIVERIFIKASI);
        assertThatThrownBy(() -> service.changeStatus(ADMIN, CLAIM,
                new ChangeClaimStatusRequestDTO(ClaimStatus.DITOLAK, " ")))
                .isInstanceOf(BadRequestException.class);
        var result =
                service.changeStatus(ADMIN, CLAIM, new ChangeClaimStatusRequestDTO(ClaimStatus.DITOLAK, " Alasan "));
        assertThat(result.rejectionCount()).isEqualTo(1);
        assertThat(result.rejectedReason()).isEqualTo("Alasan");
        var reopened = transition(ClaimStatus.DRAFT);
        assertThat(reopened.rejectedReason()).isNull();
        assertThat(reopened.rejectionCount()).isEqualTo(1);
        assertThat(reopened.submittedAt()).isEqualTo(result.submittedAt());
    }

    @Test
    void ownerTransitionsRejectAnotherAdminWithoutChangingTheClaim() {
        var otherAdmin = new CurrentUser("OTHER", "other", "Other", Role.ADMIN, null);
        assertThatThrownBy(() -> service.changeStatus(otherAdmin, CLAIM,
                new ChangeClaimStatusRequestDTO(ClaimStatus.DIBATALKAN, null))).isInstanceOf(ForbiddenException.class);
        assertThat(service.getClaimById(ADMIN, CLAIM).status()).isEqualTo(ClaimStatus.DRAFT);
    }

    @Test
    void refusesSubmissionWhenPersistedAmountsOrTotalsDisagree() {
        configureClaimItem();
        var item = new ClaimItem(ITEM, stored);
        item.edit(COMPONENT, "Incorrect amount", 2, 10, 19);
        when(items.findByClaimIdOrderById(CLAIM)).thenReturn(List.of(item));
        assertThatThrownBy(() -> transition(ClaimStatus.DIAJUKAN)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("Nilai item");
        assertThat(stored.getStatus()).isEqualTo(ClaimStatus.DRAFT);

        item.edit(COMPONENT, "Correct amount", 2, 10, 20);
        stored.recalculate(19, NOW);
        assertThatThrownBy(() -> transition(ClaimStatus.DIAJUKAN)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("Total klaim");
        assertThat(stored.getStatus()).isEqualTo(ClaimStatus.DRAFT);
        assertThat(stored.getSubmittedAt()).isNull();
    }

    @Test
    void rejectsInactiveBudgetWithoutCreatingClaim() {
        var inactive = new Budget(BUDGET, "SKL1", DATE, DATE, 100, BudgetStatus.NONAKTIF, null, NOW);
        when(budgets.findByIdForUpdate(BUDGET)).thenReturn(Optional.of(inactive));
        assertThatThrownBy(() -> service.createClaim(ADMIN, new AddClaimRequestDTO(BUDGET, DATE, null)))
                .isInstanceOf(BadRequestException.class).hasMessage("Anggaran klaim harus aktif");
        org.mockito.Mockito.verifyNoInteractions(ids);
    }

    @Test
    void listsProcurementForGlobalOperatorWithoutAFalseKitchenFilter() {
        var mbg4 = mock(Mbg4Client.class);
        var order = new Mbg4Client.PurchaseOrder("PO1", "DPR2", "Vendor", DATE, "DITUTUP", List.of(), 0L);
        when(mbg4.listEligibleOrders(null, DATE, DATE)).thenReturn(List.of(order));
        var lookup = new ClaimServiceImpl(claims, items, history, budgetService, ids, componentService, clock,
                schoolScope, mbg4);
        assertThat(lookup.getProcurementOrders(ADMIN, CLAIM, DATE, DATE)).containsExactly(order);
    }

    private void configureClaimItem() {
        claimItems.addItem(ADMIN, CLAIM, item(COMPONENT));
        var item = new ClaimItem(ITEM, stored);
        item.edit(COMPONENT, "Stored item", 2, 10, 20);
        when(items.findByClaimIdOrderById(CLAIM)).thenReturn(List.of(item));
    }

    private ClaimDetailResponseDTO transition(ClaimStatus status) {
        return service.changeStatus(ADMIN, CLAIM, new ChangeClaimStatusRequestDTO(status, null));
    }

    private static AddClaimItemRequestDTO item(String componentId) {
        return new AddClaimItemRequestDTO(componentId, "Test", BigDecimal.valueOf(2), BigDecimal.TEN);
    }
}
