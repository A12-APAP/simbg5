package id.ac.ui.cs.apap.simbg5.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClaimFinancialIntegrityTest {

    private static final String BUDGET = "ANG1";
    private static final String COMPONENT = "BGC1";
    private final ClaimItemRepository items = mock(ClaimItemRepository.class);
    private final BudgetComponentRepository components = mock(BudgetComponentRepository.class);
    private final ClaimFinancialIntegrity finance = new ClaimFinancialIntegrity(items, components);
    private final BudgetComponent component = mock(BudgetComponent.class);

    @BeforeEach
    void configureComponent() {
        when(components.findByIdAndBudget_Id(COMPONENT, BUDGET)).thenReturn(Optional.of(component));
        when(component.getId()).thenReturn(COMPONENT);
        when(component.getMaxRate()).thenReturn(100L);
        when(component.getAllocatedAmount()).thenReturn(100L);
    }

    @ParameterizedTest
    @CsvSource({"0,10", "1,0", "-1,10", "1,-10", "1.5,10", "1,1.5", "1,101",
        "2147483648,10", "2,9223372036854775807", "1,9223372036854775808"})
    void rejectsInvalidValuesRatesAndOverflow(String quantity, String price) {
        assertThatThrownBy(() -> finance.validateLine(BUDGET, request(quantity, price), "CLI1"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void validatesExactAmountAgainstOtherReservationsAndReplacesPriorTotal() {
        var reserved = usage(50, 10);
        when(items.usage(COMPONENT, "CLI1", "", ClaimStatus.RESERVING)).thenReturn(reserved);
        assertThat(finance.validateLine(BUDGET, request("5", "10"), "CLI1").amount()).isEqualTo(50);
        assertThatThrownBy(() -> finance.validateLine(BUDGET, request("6", "10"), "CLI1"))
                .isInstanceOf(ConflictException.class);
        assertThat(ClaimFinancialIntegrity.replaceTotal(40, 15, 30)).isEqualTo(55);
        assertThatThrownBy(() -> ClaimFinancialIntegrity.replaceTotal(Long.MAX_VALUE, 0, 1))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsProductOverflowEvenWhenTheUnitPriceIsWithinTheRate() {
        when(component.getMaxRate()).thenReturn(Long.MAX_VALUE);
        assertThatThrownBy(() -> finance.validateLine(BUDGET, request("2", Long.toString(Long.MAX_VALUE)), "CLI1"))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("di luar rentang Rupiah");
    }

    @Test
    void allocationFollowsReservationsAndRateStillProtectsStoredPrices() {
        assertThat(ClaimStatus.RESERVING).containsExactlyInAnyOrder(ClaimStatus.DRAFT, ClaimStatus.DIAJUKAN,
                ClaimStatus.DIVERIFIKASI, ClaimStatus.DISETUJUI);
        var reserved = usage(40, 15);
        when(items.usage(COMPONENT, "", "", ClaimStatus.RESERVING)).thenReturn(reserved);
        finance.validateUpdate(COMPONENT, 40, 15);
        assertThatThrownBy(() -> finance.validateUpdate(COMPONENT, 39, 15)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> finance.validateUpdate(COMPONENT, 60, 14)).isInstanceOf(BadRequestException.class);
    }

    private static AddClaimItemRequestDTO request(String quantity, String price) {
        return new AddClaimItemRequestDTO(COMPONENT, "Item", new BigDecimal(quantity), new BigDecimal(price));
    }

    private static ClaimItemRepository.Usage usage(long amount, long rate) {
        var usage = mock(ClaimItemRepository.Usage.class);
        when(usage.getAmount()).thenReturn(amount);
        when(usage.getMaxUnitPrice()).thenReturn(rate);
        return usage;
    }
}
