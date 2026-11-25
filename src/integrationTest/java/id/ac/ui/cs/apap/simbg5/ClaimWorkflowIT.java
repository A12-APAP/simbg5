package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranRequest;
import id.ac.ui.cs.apap.simbg5.dto.BudgetComponentRequest;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos;
import id.ac.ui.cs.apap.simbg5.dto.SekolahResponse;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.model.AnggaranStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.AnggaranService;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import java.math.BigDecimal;
import java.time.Duration;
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
    private static final ClaimDtos.StatusRequest APPROVE = new ClaimDtos.StatusRequest(ClaimStatus.DISETUJUI, null);
    private static final ClaimDtos.StatusRequest REJECT = new ClaimDtos.StatusRequest(ClaimStatus.DITOLAK, "Alasan");

    @Autowired
    private AnggaranService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;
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
                .thenReturn(Optional.of(new SekolahResponse(SCHOOL_ID, "SD Satu", "SD", "Jalan A")));
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Test material", true)));
    }

    @Test
    void persistsDraftEditsAndRequiresAnItemForSubmission() {
        var f = fixture();
        var created = draft(f);
        assertThat(created.submittedAt()).isNull();
        assertThatThrownBy(() -> transition(created, ClaimStatus.DIAJUKAN)).isInstanceOf(BadRequestException.class);
        assertThat(claims.detail(ADMIN, created.id())).isEqualTo(created);

        var firstItem = claims.addItem(ADMIN, created.id(), item(f, 60));
        var secondItem = claims.addItem(ADMIN, created.id(), item(f, 40));
        claims.deleteItem(ADMIN, created.id(), firstItem.id());
        claims.updateItem(ADMIN, created.id(), secondItem.id(), item(f, 100));
        var submitted = transition(created, ClaimStatus.DIAJUKAN);
        assertThat(submitted.totalClaim()).isEqualTo(100);
        assertThat(submitted.items()).extracting(ClaimDtos.Item::id).containsExactly(secondItem.id());
        assertThat(submitted.statusHistory()).extracting(ClaimDtos.History::status)
                .containsExactly(ClaimStatus.DRAFT, ClaimStatus.DIAJUKAN);
        assertThat(submitted.statusHistory().getLast().occurredAt()).isEqualTo(submitted.submittedAt());
    }

    @Test
    void simultaneousItemAddsKeepCapacityAndHeaderTotalConsistent() throws Exception {
        var f = fixture();
        var claim = draft(f, item(f, 10));
        assertOneSuccess(() -> claims.addItem(ADMIN, claim.id(), item(f, 50)),
                () -> claims.addItem(ADMIN, claim.id(), item(f, 50)));
        var detail = claims.detail(ADMIN, claim.id());
        assertThat(detail.items()).hasSize(2);
        assertThat(detail.totalClaim()).isEqualTo(60);
    }

    @Test
    void concurrentClaimsCompeteForCapacityAndUpdatesCountOnlyReplacement() throws Exception {
        var f = fixture();
        var first = draft(f, item(f, 10));
        var second = draft(f, item(f, 10));
        assertOneSuccess(() -> replace(first, f, 70), () -> replace(second, f, 70));
        long firstTotal = claims.detail(ADMIN, first.id()).totalClaim();
        long secondTotal = claims.detail(ADMIN, second.id()).totalClaim();
        assertThat(List.of(firstTotal, secondTotal)).containsExactlyInAnyOrder(70L, 10L);
    }

    @Test
    void claimItemWriteAndAllocationReductionUseSameParentLock() throws Exception {
        var f = fixture();
        var claim = draft(f, item(f, 40));
        assertOneSuccess(() -> replace(claim, f, 70),
                () -> components.update(f.budget(), f.component(), componentRequest(50)));
        long total = claims.detail(ADMIN, claim.id()).totalClaim();
        long allocated = components.detail(f.budget(), f.component()).allocatedAmount();
        assertThat(total).isLessThanOrEqualTo(allocated);
        assertThat(List.of(total, allocated)).isIn(List.of(70L, 100L), List.of(40L, 50L));
    }

    @Test
    void exactlyOneConcurrentStatusDecisionPersists() throws Exception {
        var f = fixture();
        var claim = draft(f, item(f, 60));
        submitAndVerify(claim);
        assertOneSuccess(() -> claims.process(PROCESSOR, claim.id(), APPROVE),
                () -> claims.process(PROCESSOR, claim.id(), REJECT));
        var decided = claims.detail(ADMIN, claim.id());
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
        var rejected = claims.process(PROCESSOR, first.id(), REJECT);
        var second = draft(f, item(f, 100));
        assertThatThrownBy(() -> transition(first, ClaimStatus.DRAFT))
                .isInstanceOf(ConflictException.class).hasMessageContaining("sisa alokasi");
        assertThat(claims.detail(ADMIN, first.id())).isEqualTo(rejected);
        assertThat(claims.detail(ADMIN, second.id())).isEqualTo(second);

        assertThat(transition(second, ClaimStatus.DIBATALKAN).submittedAt()).isNull();
        assertThatThrownBy(() -> transition(second, ClaimStatus.DIBATALKAN)).isInstanceOf(ConflictException.class);
        assertThat(components.update(f.budget(), f.component(), componentRequest(60)).allocatedAmount()).isEqualTo(60);
        assertThat(transition(first, ClaimStatus.DRAFT).totalClaim()).isEqualTo(60);
        var third = draft(f);
        assertThatThrownBy(() -> claims.addItem(ADMIN, third.id(), item(f, 1))).isInstanceOf(ConflictException.class);
    }

    @Test
    void twoReopensPreserveHistoryAndThirdRejectionRequiresNewClaim() {
        var f = fixture();
        var claim = draft(f, item(f, 100));
        for (int sequence = 1; sequence <= 3; sequence++) {
            var submitted = submitAndVerify(claim);
            var rejected = claims.process(PROCESSOR, claim.id(), REJECT);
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
        assertThat(claims.detail(ADMIN, claim.id()).statusHistory()).extracting(ClaimDtos.History::status)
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
                var blocked = pool.submit(() -> claims.addItem(ADMIN, first.id(), item(left, 10)));
                var independent = pool.submit(() -> claims.addItem(ADMIN, second.id(), item(right, 10)));
                try {
                    assertThat(independent.get(10, TimeUnit.SECONDS).amount()).isEqualTo(10);
                    assertThat(waitForParentLock()).isTrue();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
                assertThat(blocked.isDone()).isFalse();
                return blocked;
            });
            assertThat(waiting.get(10, TimeUnit.SECONDS).amount()).isEqualTo(10);
        }
    }

    private boolean waitForParentLock() throws InterruptedException {
        long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < until) {
            jdbc.execute("select pg_stat_clear_snapshot()");
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    select exists (select 1 from pg_stat_activity
                    where datname = current_database() and wait_event_type = 'Lock'
                    and query like '%from anggaran%' and query like '%for%update%')
                    """, Boolean.class))) {
                return true;
            }
            Thread.sleep(25);
        }
        return false;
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
        String budget = budgets.create(new AnggaranRequest(SCHOOL_ID, DATE, DATE,
                BigDecimal.valueOf(100), AnggaranStatus.AKTIF, null)).id();
        return new Fixture(budget, components.create(budget, componentRequest(100)).id());
    }

    private ClaimDtos.Detail draft(Fixture f, ClaimDtos.ItemRequest... requestItems) {
        var claim = claims.create(ADMIN, new ClaimDtos.Create(f.budget(), DATE, null));
        for (var request : requestItems) {
            claims.addItem(ADMIN, claim.id(), request);
        }
        return claims.detail(ADMIN, claim.id());
    }

    private ClaimDtos.Detail submitAndVerify(ClaimDtos.Detail claim) {
        var submitted = transition(claim, ClaimStatus.DIAJUKAN);
        transition(claim, ClaimStatus.DIVERIFIKASI);
        return submitted;
    }

    private ClaimDtos.Detail transition(ClaimDtos.Detail claim, ClaimStatus status) {
        return claims.process(ADMIN, claim.id(), new ClaimDtos.StatusRequest(status, null));
    }

    private void replace(ClaimDtos.Detail claim, Fixture f, long amount) {
        claims.updateItem(ADMIN, claim.id(), claim.items().getFirst().id(), item(f, amount));
    }

    private static ClaimDtos.ItemRequest item(Fixture f, long amount) {
        return new ClaimDtos.ItemRequest(f.component(), "Test item", BigDecimal.valueOf(amount), BigDecimal.ONE);
    }

    private static BudgetComponentRequest componentRequest(long amount) {
        return new BudgetComponentRequest(MATERIAL, BigDecimal.valueOf(amount), BigDecimal.TEN,
                RateBasis.TOTAL, null);
    }

    private record Fixture(String budget, String component) {
    }
}
