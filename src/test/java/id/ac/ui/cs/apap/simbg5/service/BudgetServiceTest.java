package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class BudgetServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-26T08:00:00+07:00");
    private static final String SCHOOL_ID = "SKL0001";
    private static final SchoolResponseDTO SCHOOL = new SchoolResponseDTO(SCHOOL_ID, "SD Satu", "SD", "Jalan A");

    private final Mbg2Client mbg2 = mock(Mbg2Client.class);
    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final BudgetComponentRepository components = mock(BudgetComponentRepository.class);
    private final SequenceIdGenerator ids = mock(SequenceIdGenerator.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-26T01:00:00Z"), ZoneOffset.UTC);
    private final SchoolScope schoolScope = mock(SchoolScope.class);
    private final BudgetService service = new BudgetServiceImpl(budgets, components, ids, mbg2, clock,
            schoolScope, mock(InvoicePaymentRepository.class));

    @Test
    void skipsSchoolAndAllocationQueriesWhenNoBudgetsCanBeListed() {
        var head = new id.ac.ui.cs.apap.simbg5.security.CurrentUser(
                "USR1", "head", "Kepala", id.ac.ui.cs.apap.simbg5.security.Role.KEPALA_SPPG, "DPR1");
        when(schoolScope.getSchoolIds(head)).thenReturn(java.util.Set.of());
        assertThat(service.getClaimBudgets(head)).isEmpty();
        assertThat(service.getInternalBudgets(null, null, null)).isEmpty();
        verifyNoInteractions(mbg2, components);
    }

    @Test
    void createsOnEqualDatesWithExactAmountAndInjectedClock() {
        when(mbg2.findSekolah(SCHOOL_ID)).thenReturn(Optional.of(SCHOOL));
        when(ids.next("ANG", "anggaran_id_seq")).thenReturn("ANG0001");
        when(budgets.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        BudgetResponseDTO result = service.createBudget(request("9007199254740993", DATE));
        assertThat(result.id()).isEqualTo("ANG0001");
        assertThat(result.sekolahId()).isEqualTo(SCHOOL_ID);
        assertThat(result.createdAt()).isEqualTo(NOW);
        assertThat(result.updatedAt()).isEqualTo(NOW);
        assertThat(result.totalAnggaran()).isEqualTo(9007199254740993L);
        assertThat(result.totalAllocated()).isZero();
        assertThat(result.remainingAmount()).isEqualTo(result.totalAnggaran());
    }

    @Test
    void validatesDateAndPositiveAmountBeforeAnyDependency() {
        assertThatThrownBy(() -> service.createBudget(request("1", DATE.minusDays(1))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.createBudget(request("-1", DATE))).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(ids, budgets, mbg2);
    }

    @Test
    void doesNotWriteOrAllocateIdWhenSchoolLookupFails() {
        when(mbg2.findSekolah(SCHOOL_ID)).thenReturn(Optional.empty())
                .thenThrow(new ServiceUnavailableException("Timeout"));
        assertThatThrownBy(() -> service.createBudget(request("1", DATE))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.createBudget(request("1", DATE)))
                .isInstanceOf(ServiceUnavailableException.class);
        verifyNoInteractions(ids, budgets);
    }

    @Test
    void batchesSchoolNamesAndKeepsReferenceWhenNameNoLongerExists() {
        Budget first = budget("ANG0001", SCHOOL_ID);
        Budget second = budget("ANG0002", "SKL0002");
        when(budgets.findAll(any(Sort.class))).thenReturn(List.of(first, second));
        when(mbg2.listSekolah()).thenReturn(List.of(SCHOOL));
        when(budgets.findById(first.getId())).thenReturn(Optional.of(first));
        when(mbg2.findSekolah(SCHOOL_ID)).thenReturn(Optional.of(SCHOOL));
        var list = service.getAllBudget();
        assertThat(list).extracting(BudgetResponseDTO::namaSekolah).containsExactly(SCHOOL.nama(), null);
        assertThat(list.get(1).sekolahId()).isEqualTo("SKL0002");
        assertThat(service.getBudgetById(first.getId())).isEqualTo(list.getFirst());
        verify(mbg2).listSekolah();
    }

    private static Budget budget(String id, String schoolId) {
        return new Budget(id, schoolId, DATE, DATE, 100, BudgetStatus.AKTIF, null, NOW);
    }

    private static AddBudgetRequestDTO request(String amount, LocalDate end) {
        return new AddBudgetRequestDTO(SCHOOL_ID, DATE, end, new BigDecimal(amount), BudgetStatus.AKTIF, null);
    }
}
