package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.BudgetComponentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** Real PostgreSQL transactions. The material catalog and school provider are isolated test doubles. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class BudgetComponentIT {

    private static final String MATERIAL = "test-material";
    private static final SchoolResponseDTO SCHOOL = new SchoolResponseDTO("SKL0001", "SD Satu", "SD", "Jalan A");

    @Autowired
    private BudgetService budgets;

    @Autowired
    private BudgetComponentService components;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private MaterialCatalog catalog;

    @MockitoBean
    private Mbg2Client mbg2;

    @BeforeEach
    void configureProviderDoubles() {
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Test material", true)));
        when(mbg2.findSekolah(SCHOOL.id())).thenReturn(Optional.of(SCHOOL));
        when(mbg2.listSekolah()).thenReturn(List.of(SCHOOL));
    }

    @Test
    void simultaneousCreatesCannotOversubscribeBudget() throws Exception {
        String budget = createBudget(100);
        var outcomes = race(() -> create(budget, 60), () -> create(budget, 60));
        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
        assertThat(components.getBudgetComponentsByBudgetId(budget)).hasSize(1);
        assertTotals(budget, 60, 40);
    }

    @Test
    void simultaneousUpdatesCannotOversubscribeBudget() throws Exception {
        String budget = createBudget(100);
        String first = create(budget, 20).id();
        String second = create(budget, 20).id();
        var outcomes = race(() -> update(budget, first, 60), () -> update(budget, second, 60));
        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
        assertThat(components.getBudgetComponentsByBudgetId(budget))
                .extracting(BudgetComponentResponseDTO::allocatedAmount)
                .containsExactlyInAnyOrder(20L, 60L);
        assertTotals(budget, 80, 20);
    }

    @Test
    void otherBudgetCanWriteWhileOneBudgetRowIsLocked() throws Exception {
        String locked = createBudget(100);
        String independent = createBudget(100);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<BudgetComponentResponseDTO> blocked;
            var ready = new CountDownLatch(1);
            blocked = new TransactionTemplate(transactions).execute(status -> {
                jdbc.queryForObject("select id from anggaran where id = ? for update", String.class, locked);
                var pending = pool.submit(() -> {
                    ready.countDown();
                    return create(locked, 55);
                });
                var another = pool.submit(() -> create(independent, 55));
                try {
                    assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThat(another.get(10, TimeUnit.SECONDS).anggaranId()).isEqualTo(independent);
                    assertThat(PostgresLockProbe.waitForBudgetLock(jdbc)).isTrue();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
                assertThat(pending.isDone()).isFalse();
                return pending;
            });
            assertThat(blocked.get(10, TimeUnit.SECONDS).anggaranId()).isEqualTo(locked);
        }
        assertTotals(locked, 55, 45);
        assertTotals(independent, 55, 45);
    }

    @Test
    void persistsExactBoundaryAndRollsBackRejectedCreateAndUpdate() {
        String budget = createBudget(Long.MAX_VALUE);
        var first = create(budget, Long.MAX_VALUE - 1);
        var other = create(budget, 1);
        assertThatThrownBy(() -> create(budget, 1)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> update(budget, first.id(), Long.MAX_VALUE))
                .isInstanceOf(BadRequestException.class);
        assertThat(components.getBudgetComponentsByBudgetId(budget)).hasSize(2);
        assertThat(components.getBudgetComponentById(budget, first.id())).isEqualTo(first);
        assertThat(components.getBudgetComponentById(budget, other.id())).isEqualTo(other);
        assertTotals(budget, Long.MAX_VALUE, 0);
    }

    @Test
    void budgetListAndDetailReflectCreatesAndReplacementUpdates() {
        String budget = createBudget(100);
        assertTotals(budget, 0, 100);
        var first = components.addBudgetComponent(budget, request(20, RateBasis.PER_PORSI));
        components.addBudgetComponent(budget, request(30, RateBasis.PER_HARI));
        assertTotals(budget, 50, 50);
        var updated = update(budget, first.id(), 70);
        assertThat(updated.createdAt()).isEqualTo(first.createdAt());
        assertThat(updated.rateBasis()).isEqualTo(RateBasis.TOTAL);
        assertTotals(budget, 100, 0);
    }

    @Test
    void componentCannotBeReadOrModifiedUnderAnotherBudget() {
        String parent = createBudget(100);
        String other = createBudget(100);
        var stored = create(parent, 20);
        assertThatThrownBy(() -> components.getBudgetComponentById(other, stored.id()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> update(other, stored.id(), 30)).isInstanceOf(NotFoundException.class);
        assertThat(components.getBudgetComponentsByBudgetId(other)).isEmpty();
        assertThat(components.getBudgetComponentById(parent, stored.id())).isEqualTo(stored);
    }

    private static List<Boolean> race(Callable<BudgetComponentResponseDTO> first,
                                      Callable<BudgetComponentResponseDTO> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> left = pool.submit(() -> attempt(first, barrier));
            Future<Boolean> right = pool.submit(() -> attempt(second, barrier));
            return List.of(left.get(15, TimeUnit.SECONDS), right.get(15, TimeUnit.SECONDS));
        }
    }

    private static boolean attempt(Callable<BudgetComponentResponseDTO> action,
            CyclicBarrier barrier) throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            action.call();
            return true;
        } catch (BadRequestException ex) {
            assertThat(ex).hasMessageContaining("melebihi total anggaran");
            return false;
        }
    }

    private void assertTotals(String budget, long allocated, long remaining) {
        var detail = budgets.getBudgetById(budget);
        assertThat(detail.totalAllocated()).isEqualTo(allocated);
        assertThat(detail.remainingAmount()).isEqualTo(remaining);
        assertThat(budgets.getAllBudget()).filteredOn(row -> row.id().equals(budget))
                .singleElement().isEqualTo(detail);
    }

    private String createBudget(long amount) {
        var date = LocalDate.of(2026, 11, 26);
        BudgetResponseDTO budget = budgets.createBudget(new AddBudgetRequestDTO(SCHOOL.id(), date, date,
                BigDecimal.valueOf(amount), BudgetStatus.AKTIF, null));
        return budget.id();
    }

    private BudgetComponentResponseDTO create(String budget, long amount) {
        return components.addBudgetComponent(budget, request(amount, RateBasis.TOTAL));
    }

    private BudgetComponentResponseDTO update(String budget, String id, long amount) {
        return components.updateBudgetComponent(budget, id, request(amount, RateBasis.TOTAL));
    }

    private static AddBudgetComponentRequestDTO request(long amount, RateBasis rateBasis) {
        return new AddBudgetComponentRequestDTO(MATERIAL, BigDecimal.valueOf(amount), BigDecimal.valueOf(10),
                rateBasis, null);
    }
}
