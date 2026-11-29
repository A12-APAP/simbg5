package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class BudgetComponentServiceTest {

    private static final String BUDGET = "ANG0001";
    private static final String MATERIAL = "test-material";
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-26T09:00:00+07:00");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-26T02:00:00Z"), ZoneOffset.UTC);

    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final BudgetComponentRepository components = mock(BudgetComponentRepository.class);
    private final SequenceIdGenerator ids = mock(SequenceIdGenerator.class);
    private final MaterialCatalog catalog = mock(MaterialCatalog.class);
    private final ClaimItemRepository usage = mock(ClaimItemRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final SimpleTransactionStatus status = new SimpleTransactionStatus();
    private final BudgetService budgetService =
            new BudgetServiceImpl(budgets, components, ids, mock(Mbg2Client.class), CLOCK,
                    mock(SchoolScope.class), mock(InvoicePaymentRepository.class));
    private final BudgetComponentService service = new BudgetComponentServiceImpl(budgets, components, ids,
            Optional.of(catalog), usage, CLOCK, transactions, budgetService);

    @BeforeEach
    void configureBudgetAndCatalog() {
        when(budgets.existsById(BUDGET)).thenReturn(true);
        when(catalog.findById(MATERIAL))
                .thenReturn(Optional.of(new MaterialCatalog.Material("Test material name", true)));
    }

    @Test
    void writesExactAllocationAndCatalogNameAtInclusiveBoundary() {
        when(budgets.findByIdForUpdate(BUDGET)).thenReturn(Optional.of(budget(Long.MAX_VALUE)));
        when(transactions.getTransaction(any())).thenReturn(status);
        when(ids.next("BGC", "budget_component_id_seq")).thenReturn("BGC0001");
        when(components.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var result = service.addBudgetComponent(BUDGET, request(Long.toString(Long.MAX_VALUE), "0"));
        assertThat(result.id()).isEqualTo("BGC0001");
        assertThat(result.componentName()).isEqualTo("Test material name");
        assertThat(result.allocatedAmount()).isEqualTo(Long.MAX_VALUE);
        assertThat(result.maxRate()).isZero();
        assertThat(result.createdAt()).isEqualTo(NOW);
        assertThat(result.updatedAt()).isEqualTo(NOW);
        verify(transactions).commit(status);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "9223372036854775808"})
    void rejectsInvalidAllocationBeforeStartingTransaction(String value) {
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request(value, "1")))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(ids, transactions, components);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.5", "9223372036854775808"})
    void rejectsInvalidMaxRateBeforeStartingTransaction(String value) {
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request("1", value)))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(ids, transactions, components);
    }

    @Test
    void rejectsMissingInactiveAndUnavailableCatalogBeforeTakingLock() {
        when(catalog.findById(MATERIAL)).thenReturn(Optional.empty())
                .thenReturn(Optional.of(new MaterialCatalog.Material("Test inactive name", false)))
                .thenThrow(new ServiceUnavailableException("Timeout"));
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request("1", "0")))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request("1", "0")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request("1", "0")))
                .isInstanceOf(ServiceUnavailableException.class);
        verifyNoInteractions(ids, transactions, components);
    }

    @Test
    void updateRejectsMissingInactiveAndUnavailableCatalogBeforeStartingTransaction() {
        String componentId = "BGC0001";
        when(components.existsByIdAndBudget_Id(componentId, BUDGET)).thenReturn(true);
        when(catalog.findById(MATERIAL)).thenReturn(Optional.empty())
                .thenReturn(Optional.of(new MaterialCatalog.Material("Test inactive name", false)))
                .thenThrow(new ServiceUnavailableException("Timeout"));
        AddBudgetComponentRequestDTO request = request("1", "0");

        assertThatThrownBy(() -> service.updateBudgetComponent(BUDGET, componentId, request))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.updateBudgetComponent(BUDGET, componentId, request))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateBudgetComponent(BUDGET, componentId, request))
                .isInstanceOf(ServiceUnavailableException.class);
        verify(components, times(3)).existsByIdAndBudget_Id(componentId, BUDGET);
        verifyNoMoreInteractions(components);
        verifyNoInteractions(budgets, ids, transactions, usage);
    }

    @Test
    void cannotOverflowWhenAnotherComponentUsesTheEntireBudget() {
        when(budgets.findByIdForUpdate(BUDGET)).thenReturn(Optional.of(budget(Long.MAX_VALUE)));
        when(components.totalAllocated(BUDGET)).thenReturn(Long.MAX_VALUE);
        when(transactions.getTransaction(any())).thenReturn(status);
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request("1", "0")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("melebihi");
        verify(transactions).rollback(status);
        verifyNoInteractions(ids);
    }

    @Test
    void updateExcludesOldAllocationAndInvokesFutureUsagePolicyUnderLock() {
        Budget budget = budget(100);
        var component = new BudgetComponent("BGC0001", budget, NOW.minusDays(1));
        component.update(MATERIAL, "Original", 20, 5, RateBasis.PER_PORSI, null, NOW.minusDays(1));
        when(components.existsByIdAndBudget_Id(component.getId(), BUDGET)).thenReturn(true);
        when(components.findByIdAndBudget_Id(component.getId(), BUDGET)).thenReturn(Optional.of(component));
        when(budgets.findByIdForUpdate(BUDGET)).thenReturn(Optional.of(budget));
        when(components.totalAllocated(BUDGET)).thenReturn(60L);
        when(transactions.getTransaction(any())).thenReturn(status);
        when(components.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        when(usage.usage(component.getId(), "", "", ClaimStatus.RESERVING))
                .thenReturn(mock(ClaimItemRepository.Usage.class));
        var result = service.updateBudgetComponent(BUDGET, component.getId(), request("60", "1"));
        assertThat(result.allocatedAmount()).isEqualTo(60);
        assertThat(result.componentName()).isEqualTo("Test material name");
        assertThat(result.createdAt()).isEqualTo(NOW.minusDays(1));
        var order = org.mockito.Mockito.inOrder(budgets, usage, components);
        order.verify(budgets).findByIdForUpdate(BUDGET);
        order.verify(usage).usage(component.getId(), "", "", ClaimStatus.RESERVING);
        order.verify(components).saveAndFlush(component);
    }

    @Test
    void refusesAProviderNameThatCannotBeStoredBeforeStartingATransaction() {
        when(catalog.findById(MATERIAL))
                .thenReturn(Optional.of(new MaterialCatalog.Material("x".repeat(256), true)));
        assertThatThrownBy(() -> service.addBudgetComponent(BUDGET, request("1", "1")))
                .isInstanceOf(ServiceUnavailableException.class);
        verifyNoInteractions(transactions, ids);
    }

    private static Budget budget(long amount) {
        var date = LocalDate.of(2026, 11, 26);
        return new Budget(BUDGET, "SKL0001", date, date, amount, BudgetStatus.AKTIF, null, NOW);
    }

    private static AddBudgetComponentRequestDTO request(String amount, String rate) {
        return new AddBudgetComponentRequestDTO(MATERIAL, new BigDecimal(amount), new BigDecimal(rate),
                RateBasis.TOTAL, null);
    }
}
