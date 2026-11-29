package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimStatusLogResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.ClaimItemService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Real PostgreSQL locks and rollback. School and material lookups are test doubles. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ClaimWorkflowIT {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final CurrentUser ADMIN = new CurrentUser("ADMIN-1", "admin", "Admin", Role.ADMIN, null);
    private static final CurrentUser PROCESSOR =
            new CurrentUser("COORD-1", "koordinator", "Koordinator", Role.KOORDINATOR_BGN, null);
    private static final String MATERIAL = "test-material";
    private static final String SCHOOL_ID = "SKL0001";
    private static final ChangeClaimStatusRequestDTO APPROVE =
            new ChangeClaimStatusRequestDTO(ClaimStatus.DISETUJUI, null);
    private static final ChangeClaimStatusRequestDTO REJECT =
            new ChangeClaimStatusRequestDTO(ClaimStatus.DITOLAK, "Alasan");
    @Autowired
    private BudgetService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;

    @Autowired
    private ClaimItemService claimItems;
    @Autowired
    private PlatformTransactionManager transactions;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private Mbg2Client mbg2;
    @MockitoBean
    private MaterialCatalog catalog;

    @BeforeEach
    void providers() {
        when(mbg2.findSekolah(SCHOOL_ID))
                .thenReturn(Optional.of(new SchoolResponseDTO(SCHOOL_ID, "SD Satu", "SD", "Jalan A")));
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Test material", true)));
    }

    @Test
    void persistsDraftEditsAndRequiresAnItemForSubmission() {
        var f = fixture();
        var created = draft(f);
        assertThat(created.submittedAt()).isNull();
        assertThatThrownBy(() -> transition(created, ClaimStatus.DIAJUKAN)).isInstanceOf(BadRequestException.class);
        assertThat(claims.getClaimById(ADMIN, created.id())).isEqualTo(created);

        var firstItem = claimItems.addItem(ADMIN, created.id(), item(f, 60));
        var secondItem = claimItems.addItem(ADMIN, created.id(), item(f, 40));
        claimItems.deleteItem(ADMIN, created.id(), firstItem.id());
        claimItems.updateItem(ADMIN, created.id(), secondItem.id(), item(f, 100));
        var submitted = transition(created, ClaimStatus.DIAJUKAN);
        assertThat(submitted.totalClaim()).isEqualTo(100);
        assertThat(submitted.items()).extracting(ClaimItemResponseDTO::id).containsExactly(secondItem.id());
        assertThat(submitted.statusHistory()).extracting(ClaimStatusLogResponseDTO::status)
                .containsExactly(ClaimStatus.DRAFT, ClaimStatus.DIAJUKAN);
        assertThat(submitted.statusHistory().getLast().occurredAt()).isEqualTo(submitted.submittedAt());
    }

    @Test
    void simultaneousItemAddsKeepCapacityAndHeaderTotalConsistent() throws Exception {
        var f = fixture();
        var claim = draft(f, item(f, 10));
        assertOneSuccess(() -> claimItems.addItem(ADMIN, claim.id(), item(f, 50)),
                () -> claimItems.addItem(ADMIN, claim.id(), item(f, 50)));
        var detail = claims.getClaimById(ADMIN, claim.id());
        assertThat(detail.items()).hasSize(2);
        assertThat(detail.totalClaim()).isEqualTo(60);
    }

    @Test
    void concurrentClaimsCompeteForCapacityAndUpdatesCountOnlyReplacement() throws Exception {
        var f = fixture();
        var first = draft(f, item(f, 10));
        var second = draft(f, item(f, 10));
        assertOneSuccess(() -> replace(first, f, 70), () -> replace(second, f, 70));
        long firstTotal = claims.getClaimById(ADMIN, first.id()).totalClaim();
        long secondTotal = claims.getClaimById(ADMIN, second.id()).totalClaim();
        assertThat(List.of(firstTotal, secondTotal)).containsExactlyInAnyOrder(70L, 10L);
    }

    @Test
    void claimItemWriteAndAllocationReductionUseSameParentLock() throws Exception {
        var f = fixture();
        var claim = draft(f, item(f, 40));
        assertOneSuccess(() -> replace(claim, f, 70),
                () -> components.updateBudgetComponent(f.budget(), f.component(), componentRequest(50)));
        long total = claims.getClaimById(ADMIN, claim.id()).totalClaim();
        long allocated = components.getBudgetComponentById(f.budget(), f.component()).allocatedAmount();
        assertThat(total).isLessThanOrEqualTo(allocated);
        assertThat(List.of(total, allocated)).isIn(List.of(70L, 100L), List.of(40L, 50L));
    }

    @Test
    void exactlyOneConcurrentStatusDecisionPersists() throws Exception {
        var f = fixture();
        var claim = draft(f, item(f, 60));
        submitAndVerify(claim);
        assertOneSuccess(() -> claims.changeStatus(PROCESSOR, claim.id(), APPROVE),
                () -> claims.changeStatus(PROCESSOR, claim.id(), REJECT));
        var decided = claims.getClaimById(ADMIN, claim.id());
        assertThat(decided.statusHistory()).hasSize(4);
        assertThat(decided.statusHistory().getLast().actorId()).isEqualTo(PROCESSOR.id());
        assertThat(decided.statusHistory().getLast().status()).isEqualTo(decided.status());
        assertThat(decided.status()).isIn(ClaimStatus.DISETUJUI, ClaimStatus.DITOLAK);
    }

    @Test
    void rejectionReleasesFundsAndFailedReopenLeavesEveryRowUnchanged() {
        var f = fixture();
        var first = draft(f, item(f, 30), item(f, 30));
        submitAndVerify(first);
        var rejected = claims.changeStatus(PROCESSOR, first.id(), REJECT);
        var second = draft(f, item(f, 100));
        assertThatThrownBy(() -> transition(first, ClaimStatus.DRAFT))
                .isInstanceOf(ConflictException.class).hasMessageContaining("sisa alokasi");
        assertThat(claims.getClaimById(ADMIN, first.id())).isEqualTo(rejected);
        assertThat(claims.getClaimById(ADMIN, second.id())).isEqualTo(second);

        assertThat(transition(second, ClaimStatus.DIBATALKAN).submittedAt()).isNull();
        assertThatThrownBy(() -> transition(second, ClaimStatus.DIBATALKAN)).isInstanceOf(ConflictException.class);
        assertThat(components.updateBudgetComponent(f.budget(), f.component(), componentRequest(60)).allocatedAmount())
                .isEqualTo(60);
        assertThat(transition(first, ClaimStatus.DRAFT).totalClaim()).isEqualTo(60);
        var third = draft(f);
        assertThatThrownBy(() -> claimItems.addItem(ADMIN, third.id(), item(f, 1)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void twoReopensPreserveHistoryAndThirdRejectionRequiresNewClaim() {
        var f = fixture();
        var claim = draft(f, item(f, 100));
        for (int sequence = 1; sequence <= 3; sequence++) {
            var submitted = submitAndVerify(claim);
            var rejected = claims.changeStatus(PROCESSOR, claim.id(), REJECT);
            assertThat(rejected.rejectionCount()).isEqualTo(sequence);
            assertThat(rejected.statusHistory().getLast().reason()).isEqualTo("Alasan");
            if (sequence < 3) {
                var reopened = transition(claim, ClaimStatus.DRAFT);
                assertThat(reopened.submittedAt()).isEqualTo(submitted.submittedAt());
            }
        }
        assertThatThrownBy(() -> transition(claim, ClaimStatus.DRAFT))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Batas penolakan");
        assertThatThrownBy(() -> transition(claim, ClaimStatus.DIAJUKAN)).isInstanceOf(ConflictException.class);
        assertThat(claims.getClaimById(ADMIN, claim.id()).statusHistory()).extracting(ClaimStatusLogResponseDTO::status)
                .containsExactly(ClaimStatus.DRAFT, ClaimStatus.DIAJUKAN, ClaimStatus.DIVERIFIKASI, ClaimStatus.DITOLAK,
                        ClaimStatus.DRAFT, ClaimStatus.DIAJUKAN, ClaimStatus.DIVERIFIKASI, ClaimStatus.DITOLAK,
                        ClaimStatus.DRAFT, ClaimStatus.DIAJUKAN, ClaimStatus.DIVERIFIKASI, ClaimStatus.DITOLAK);
        assertThat(draft(f, item(f, 100)).totalClaim()).isEqualTo(100);
    }

    @Test
    void cancellationOfSubmittedClaimPreservesSubmissionTimeAndReleasesFunds() {
        var f = fixture();
        var claim = draft(f, item(f, 100));
        var submitted = transition(claim, ClaimStatus.DIAJUKAN);
        assertThat(transition(claim, ClaimStatus.DIBATALKAN).submittedAt()).isEqualTo(submitted.submittedAt());
        assertThat(draft(f, item(f, 100)).totalClaim()).isEqualTo(100);
    }

    @Test
    void independentBudgetCanWriteWhileAnotherClaimWaitsForParentLock() throws Exception {
        var left = fixture();
        var right = fixture();
        var first = draft(left, item(left, 10));
        var second = draft(right, item(right, 10));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var waiting = new TransactionTemplate(transactions).execute(status -> {
                jdbc.queryForObject("select id from anggaran where id = ? for update", String.class, left.budget());
                var blocked = pool.submit(() -> claimItems.addItem(ADMIN, first.id(), item(left, 10)));
                var independent = pool.submit(() -> claimItems.addItem(ADMIN, second.id(), item(right, 10)));
                try {
                    assertThat(independent.get(10, TimeUnit.SECONDS).amount()).isEqualTo(10);
                    assertThat(PostgresLockProbe.waitForBudgetLock(jdbc)).isTrue();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
                assertThat(blocked.isDone()).isFalse();
                return blocked;
            });
            assertThat(waiting.get(10, TimeUnit.SECONDS).amount()).isEqualTo(10);
        }
    }

    private static void assertOneSuccess(Runnable first, Runnable second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var left = pool.submit(() -> attempt(barrier, first));
            var right = pool.submit(() -> attempt(barrier, second));
            assertThat(List.of(left.get(15, TimeUnit.SECONDS), right.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    private static boolean attempt(CyclicBarrier barrier, Runnable work) throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            work.run();
            return true;
        } catch (BadRequestException | ConflictException ex) {
            return false;
        }
    }

    private Fixture fixture() {
        String budget = budgets.createBudget(new AddBudgetRequestDTO(SCHOOL_ID, DATE, DATE,
                BigDecimal.valueOf(100), BudgetStatus.AKTIF, null)).id();
        return new Fixture(budget, components.addBudgetComponent(budget, componentRequest(100)).id());
    }

    private ClaimDetailResponseDTO draft(Fixture f, AddClaimItemRequestDTO... requestItems) {
        var claim = claims.createClaim(ADMIN, new AddClaimRequestDTO(f.budget(), DATE, null));
        for (var request : requestItems) {
            claimItems.addItem(ADMIN, claim.id(), request);
        }
        return claims.getClaimById(ADMIN, claim.id());
    }

    private ClaimDetailResponseDTO submitAndVerify(ClaimDetailResponseDTO claim) {
        var submitted = transition(claim, ClaimStatus.DIAJUKAN);
        transition(claim, ClaimStatus.DIVERIFIKASI);
        return submitted;
    }

    private ClaimDetailResponseDTO transition(ClaimDetailResponseDTO claim, ClaimStatus status) {
        return claims.changeStatus(ADMIN, claim.id(), new ChangeClaimStatusRequestDTO(status, null));
    }

    private void replace(ClaimDetailResponseDTO claim, Fixture f, long amount) {
        claimItems.updateItem(ADMIN, claim.id(), claim.items().getFirst().id(), item(f, amount));
    }

    private static AddClaimItemRequestDTO item(Fixture f, long amount) {
        return new AddClaimItemRequestDTO(f.component(), "Test item", BigDecimal.valueOf(amount), BigDecimal.ONE);
    }

    private static AddBudgetComponentRequestDTO componentRequest(long amount) {
        return new AddBudgetComponentRequestDTO(MATERIAL, BigDecimal.valueOf(amount), BigDecimal.TEN,
                RateBasis.TOTAL, null);
    }

    private record Fixture(String budget, String component) {
    }
}
