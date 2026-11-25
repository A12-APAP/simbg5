package id.ac.ui.cs.apap.simbg5.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranRequest;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranResponse;
import id.ac.ui.cs.apap.simbg5.dto.SekolahResponse;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.Anggaran;
import id.ac.ui.cs.apap.simbg5.model.AnggaranStatus;
import id.ac.ui.cs.apap.simbg5.repository.AnggaranRepository;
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

class AnggaranServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-26T08:00:00+07:00");
    private static final String SCHOOL_ID = "SKL0001";
    private static final SekolahResponse SCHOOL = new SekolahResponse(SCHOOL_ID, "SD Satu", "SD", "Jalan A");

    private final Mbg2Client mbg2 = mock(Mbg2Client.class);
    private final AnggaranRepository budgets = mock(AnggaranRepository.class);
    private final BudgetComponentRepository components = mock(BudgetComponentRepository.class);
    private final SequenceIdGenerator ids = mock(SequenceIdGenerator.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-26T01:00:00Z"), ZoneOffset.UTC);
    private final AnggaranService service = new AnggaranService(budgets, components, ids, mbg2, clock);

    @Test
    void createsOnEqualDatesWithExactAmountAndInjectedClock() {
        when(mbg2.findSekolah(SCHOOL_ID)).thenReturn(Optional.of(SCHOOL));
        when(ids.next("ANG", "anggaran_id_seq")).thenReturn("ANG0001");
        when(budgets.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AnggaranResponse result = service.create(request("9007199254740993", DATE));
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
        assertThatThrownBy(() -> service.create(request("1", DATE.minusDays(1))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.create(request("-1", DATE))).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(ids, budgets, mbg2);
    }

    @Test
    void doesNotWriteOrAllocateIdWhenSchoolLookupFails() {
        when(mbg2.findSekolah(SCHOOL_ID)).thenReturn(Optional.empty())
                .thenThrow(new ServiceUnavailableException("Timeout"));
        assertThatThrownBy(() -> service.create(request("1", DATE))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.create(request("1", DATE))).isInstanceOf(ServiceUnavailableException.class);
        verifyNoInteractions(ids, budgets);
    }

    @Test
    void batchesSchoolNamesAndKeepsReferenceWhenNameNoLongerExists() {
        Anggaran first = budget("ANG0001", SCHOOL_ID);
        Anggaran second = budget("ANG0002", "SKL0002");
        when(budgets.findAll(any(Sort.class))).thenReturn(List.of(first, second));
        when(mbg2.listSekolah()).thenReturn(List.of(SCHOOL));
        when(budgets.findById(first.getId())).thenReturn(Optional.of(first));
        when(mbg2.findSekolah(SCHOOL_ID)).thenReturn(Optional.of(SCHOOL));
        var list = service.list();
        assertThat(list).extracting(AnggaranResponse::namaSekolah).containsExactly(SCHOOL.nama(), null);
        assertThat(list.get(1).sekolahId()).isEqualTo("SKL0002");
        assertThat(service.detail(first.getId())).isEqualTo(list.getFirst());
        verify(mbg2).listSekolah();
    }

    private static Anggaran budget(String id, String schoolId) {
        return new Anggaran(id, schoolId, DATE, DATE, 100, AnggaranStatus.AKTIF, null, NOW);
    }

    private static AnggaranRequest request(String amount, LocalDate end) {
        return new AnggaranRequest(SCHOOL_ID, DATE, end, new BigDecimal(amount), AnggaranStatus.AKTIF, null);
    }
}
