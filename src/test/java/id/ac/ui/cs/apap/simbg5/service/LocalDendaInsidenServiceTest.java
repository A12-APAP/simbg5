package id.ac.ui.cs.apap.simbg5.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.DendaInsiden;
import id.ac.ui.cs.apap.simbg5.repository.DendaInsidenRepository;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CreateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.UpdateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import org.springframework.dao.DataIntegrityViolationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class LocalDendaInsidenServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-03T08:00:00+07:00");
    private static final CurrentUser ADMIN = new CurrentUser("ADM1", "admin", "Admin", Role.ADMIN, null);
    private static final CurrentUser OPERATOR =
            new CurrentUser("OP1", "operator", "Operator", Role.OPERATOR_SEKOLAH, null);

    private final DendaInsidenRepository repository = mock(DendaInsidenRepository.class);
    private final Mbg2Client mbg2 = mock(Mbg2Client.class);
    private final DendaInsidenService service = new DendaInsidenServiceImpl(repository, mbg2);

    @Test
    void emptyLocalListDoesNotRequireIncidentProvider() {
        assertThat(service.getAll(ADMIN)).isEmpty();
        verify(mbg2, never()).listIncidents();
    }

    @Test
    void operatorCannotWriteThroughService() {
        var request = new CreateDendaRequestDTO("INS1", "Jenis", BigDecimal.ONE, "Uji");
        assertThatThrownBy(() -> service.create(OPERATOR, request)).isInstanceOf(ForbiddenException.class);
        verify(mbg2, never()).findIncident("INS1");
    }

    @Test
    void updateRejectsSchoolChangeWithoutModifyingPenalty() {
        var active = new DendaInsiden("DND1", "INS1", "SKL1", "Jenis", BigDecimal.ONE, "DITETAPKAN",
                "Alasan", NOW, "USR1");
        when(repository.findLockedById("DND1")).thenReturn(Optional.of(active));
        when(mbg2.findIncident("INS1")).thenReturn(Optional.of(incident("INS1", "SKL2")));
        var request = new UpdateDendaRequestDTO("Baru", BigDecimal.TEN, "Uji");
        assertThatThrownBy(() -> service.update(ADMIN, "DND1", request)).isInstanceOf(ConflictException.class);
        assertThat(active.getNominal()).isEqualTo(BigDecimal.ONE);
    }

    @Test
    void skipsOccupiedIdAndDoesNotTreatOtherDatabaseErrorsAsDuplicate() {
        when(mbg2.findIncident("INS1")).thenReturn(Optional.of(incident("INS1", "SKL1")));
        when(repository.nextNumber()).thenReturn(1L, 10000L);
        when(repository.existsById("DND0001")).thenReturn(true);
        var failure = new DataIntegrityViolationException("constraint");
        when(repository.saveAndFlush(org.mockito.ArgumentMatchers.any())).thenThrow(failure);
        var request = new CreateDendaRequestDTO("INS1", "Jenis", BigDecimal.ONE, "Uji");
        assertThatThrownBy(() -> service.create(ADMIN, request)).isSameAs(failure);
        verify(repository).saveAndFlush(org.mockito.ArgumentMatchers.argThat(p -> "DND10000".equals(p.getId())));
    }

    @Test
    void rejectsMismatchedReportBeforeAllocatingAnId() {
        when(mbg2.findIncident("INS1")).thenReturn(Optional.of(incident("OTHER", "SKL1")));
        var request = new CreateDendaRequestDTO(
                "INS1", "Jenis", BigDecimal.ONE, "Alasan");
        assertThatThrownBy(() -> service.create(ADMIN, request)).isInstanceOf(ServiceUnavailableException.class);
        verify(repository, never()).nextNumber();
    }

    @Test
    void returnsLocalRowsWithTheirRemoteIncidentDetails() {
        var incident = incident("INS1", "SKL1");
        var penalty = penalty("DND1", incident);
        when(repository.findAll(Sort.by(Sort.Direction.DESC, "ditetapkanAt", "id"))).thenReturn(List.of(penalty));
        when(mbg2.listIncidents()).thenReturn(List.of(incident));

        var result = service.getAll(ADMIN);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo("DND1");
        assertThat(result.getFirst().laporanInsiden()).isEqualTo(incident);
        assertThat(result.getFirst().nominal()).isEqualByComparingTo("250000");
    }

    @Test
    void emptyOperatorScopeDoesNotQueryLocalRowsOrIncidents() {
        when(mbg2.listSchoolsForOperator(OPERATOR.id())).thenReturn(List.of());

        assertThat(service.getAll(OPERATOR)).isEmpty();

        verify(repository, never()).findAll(Sort.by(Sort.Direction.DESC, "ditetapkanAt", "id"));
        verify(mbg2, never()).listIncidents();
    }

    @Test
    void hidesPenaltyOutsideOperatorSchoolScopeBeforeLoadingIncident() {
        var incident = incident("INS2", "SKL2");
        var penalty = penalty("DND2", incident);
        when(repository.findById(penalty.getId())).thenReturn(Optional.of(penalty));
        when(mbg2.listSchoolsForOperator(OPERATOR.id()))
                .thenReturn(List.of(new SchoolResponseDTO("SKL1", "SD Satu", "SD", "Jalan A")));

        assertThatThrownBy(() -> service.getDetail(OPERATOR, penalty.getId())).isInstanceOf(NotFoundException.class);

        verify(mbg2, never()).findIncident(incident.id());
    }

    @Test
    void missingLocalPenaltyIsNotFound() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDetail(ADMIN, "missing")).isInstanceOf(NotFoundException.class);
        verify(mbg2, never()).findIncident("missing");
    }

    @Test
    void doesNotAttachIncidentDetailsWhenStoredSchoolDoesNotMatchMbg2() {
        var incident = incident("INS2", "SKL2");
        var inconsistentPenalty = new DendaInsiden("DND2", incident.id(), "SKL1", "Jenis fixture",
                BigDecimal.valueOf(250000), "status-fixture", "Alasan fixture", NOW, "USR1");
        when(repository.findAll(Sort.by(Sort.Direction.DESC, "ditetapkanAt", "id")))
                .thenReturn(List.of(inconsistentPenalty));
        when(mbg2.listIncidents()).thenReturn(List.of(incident));

        var result = service.getAll(ADMIN);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().sekolahId()).isEqualTo("SKL1");
        assertThat(result.getFirst().laporanInsiden()).isNull();
    }

    @Test
    void propagatesMbg2OutageWhenEnrichingPenaltyList() {
        var incident = incident("INS1", "SKL1");
        when(repository.findAll(Sort.by(Sort.Direction.DESC, "ditetapkanAt", "id")))
                .thenReturn(List.of(penalty("DND1", incident)));
        when(mbg2.listIncidents()).thenThrow(new ServiceUnavailableException("MBG2 offline"));

        assertThatThrownBy(() -> service.getAll(ADMIN)).isInstanceOf(ServiceUnavailableException.class);
    }

    private static IncidentResponseDTO incident(String id, String schoolId) {
        return new IncidentResponseDTO(id, schoolId, "Sekolah", LocalDate.of(2026, 12, 1),
                "INSIDEN", "RINGAN", "Deskripsi", "SELESAI");
    }

    private static DendaInsiden penalty(String id, IncidentResponseDTO incident) {
        return new DendaInsiden(id, incident.id(), incident.sekolahId(), "Jenis fixture", BigDecimal.valueOf(250000),
                "status-fixture", "Alasan fixture", NOW, "USR1");
    }
}
