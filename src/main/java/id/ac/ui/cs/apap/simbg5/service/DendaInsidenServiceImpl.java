package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.dendainsiden.DendaInsidenResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.DendaInsiden;
import id.ac.ui.cs.apap.simbg5.repository.DendaInsidenRepository;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.util.HashMap;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CreateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.UpdateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CancelDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import org.springframework.dao.DataIntegrityViolationException;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("localDendaInsidenService")
@Transactional(readOnly = true)
public class DendaInsidenServiceImpl implements DendaInsidenService {

    private static final Sort NEWEST = Sort.by(Sort.Direction.DESC, "ditetapkanAt", "id");

    private final DendaInsidenRepository dendaInsidenRepository;
    private final Mbg2Client mbg2;

    public DendaInsidenServiceImpl(DendaInsidenRepository dendaInsidenRepository, Mbg2Client mbg2) {
        this.dendaInsidenRepository = dendaInsidenRepository;
        this.mbg2 = mbg2;
    }

    @Override
    public List<DendaInsidenResponseDTO> getAll(CurrentUser user) {
        List<DendaInsiden> dendaInsiden;
        if (user.hasRole(Role.OPERATOR_SEKOLAH)) {
            Set<String> schoolIds = findOperatorSchools(user);
            if (schoolIds.isEmpty()) {
                return List.of();
            }
            dendaInsiden = dendaInsidenRepository.findAllBySekolahIdIn(schoolIds, NEWEST);
        } else {
            dendaInsiden = dendaInsidenRepository.findAll(NEWEST);
        }
        if (dendaInsiden.isEmpty()) {
            return List.of();
        }

        Map<String, IncidentResponseDTO> incidentById = findIncidents();
        return dendaInsiden.stream().map(penalty -> toResponse(penalty,
                incidentById.get(penalty.getLaporanInsidenId()))).toList();
    }

    @Override
    public DendaInsidenResponseDTO getDetail(CurrentUser user, String id) {
        DendaInsiden penalty = dendaInsidenRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Denda insiden tidak ditemukan"));
        if (user.hasRole(Role.OPERATOR_SEKOLAH) && !findOperatorSchools(user).contains(penalty.getSekolahId())) {
            throw new NotFoundException("Denda insiden tidak ditemukan");
        }

        IncidentResponseDTO incident = mbg2.findIncident(penalty.getLaporanInsidenId()).orElse(null);
        return toResponse(penalty, incident);
    }

    @Override
    @Transactional
    public DendaInsidenResponseDTO create(CurrentUser user, CreateDendaRequestDTO request) {
        requireManager(user);
        String report = request.laporanInsidenId().strip();
        if (dendaInsidenRepository.findByLaporanInsidenId(report).isPresent()) {
            throw new ConflictException("Laporan sudah memiliki denda");
        }
        IncidentResponseDTO incident = eligibleIncident(report);
        String id;
        do {
            id = String.format(Locale.ROOT, "DND%04d", dendaInsidenRepository.nextNumber());
        } while (dendaInsidenRepository.existsById(id));
        var penalty = new DendaInsiden(id, report, incident.sekolahId(), request.jenisDenda().strip(),
                request.nominal(), "DITETAPKAN", request.alasan().strip(), OffsetDateTime.now(), user.id());
        try {
            dendaInsidenRepository.saveAndFlush(penalty);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new ConflictException("Denda sudah terdaftar");
            }
            throw ex;
        }
        return toResponse(penalty, incident);
    }

    @Override
    @Transactional
    public DendaInsidenResponseDTO update(CurrentUser user, String id, UpdateDendaRequestDTO request) {
        requireManager(user);
        DendaInsiden penalty = activePenalty(id);
        IncidentResponseDTO incident = eligibleIncident(penalty.getLaporanInsidenId());
        if (!penalty.getSekolahId().equals(incident.sekolahId())) {
            throw new ConflictException("Sekolah laporan telah berubah");
        }
        penalty.update(request.jenisDenda().strip(), request.nominal(), request.alasan().strip());
        return toResponse(penalty, incident);
    }

    @Override
    @Transactional
    public DendaInsidenResponseDTO cancel(CurrentUser user, String id, CancelDendaRequestDTO request) {
        requireManager(user);
        DendaInsiden penalty = activePenalty(id);
        penalty.cancel(user.id(), OffsetDateTime.now(), request.cancellationReason().strip());
        return toResponse(penalty, null);
    }

    private static void requireManager(CurrentUser user) {
        if (!user.hasRole(Role.ADMIN) && !user.hasRole(Role.KOORDINATOR_BGN)) {
            throw new ForbiddenException("Tidak berwenang mengelola denda");
        }
    }

    private DendaInsiden activePenalty(String id) {
        DendaInsiden penalty = dendaInsidenRepository.findLockedById(id)
                .orElseThrow(() -> new NotFoundException("Denda insiden tidak ditemukan"));
        if (!"DITETAPKAN".equals(penalty.getStatus())) {
            throw new ConflictException("Denda tidak aktif");
        }
        return penalty;
    }

    private IncidentResponseDTO eligibleIncident(String id) {
        IncidentResponseDTO incident = mbg2.findIncident(id)
                .orElseThrow(() -> new NotFoundException("Laporan insiden tidak ditemukan"));
        if (!id.equals(incident.id()) || incident.sekolahId() == null || incident.sekolahId().isBlank()
                || incident.sekolahId().length() > 64 || incident.status() == null) {
            throw new ServiceUnavailableException("Data laporan insiden tidak valid");
        }
        if (!"SELESAI".equals(incident.status())) {
            throw new ConflictException("Laporan insiden belum selesai");
        }
        return incident;
    }

    private Map<String, IncidentResponseDTO> findIncidents() {
        Map<String, IncidentResponseDTO> incidentById = new HashMap<>();
        for (IncidentResponseDTO incident : mbg2.listIncidents()) {
            incidentById.putIfAbsent(incident.id(), incident);
        }
        return incidentById;
    }

    private Set<String> findOperatorSchools(CurrentUser user) {
        return mbg2.listSchoolsForOperator(user.id()).stream()
                .map(SchoolResponseDTO::id).collect(Collectors.toSet());
    }

    private static DendaInsidenResponseDTO toResponse(DendaInsiden penalty, IncidentResponseDTO incident) {
        if (incident != null && !Objects.equals(penalty.getSekolahId(), incident.sekolahId())) {
            incident = null;
        }
        return new DendaInsidenResponseDTO(penalty.getId(), penalty.getLaporanInsidenId(), penalty.getSekolahId(),
                penalty.getJenisDenda(), penalty.getNominal(), penalty.getAlasan(), penalty.getStatus(),
                penalty.getDitetapkanAt(), penalty.getDitetapkanBy(), incident,
                penalty.getCancelledAt(), penalty.getCancelledBy(), penalty.getCancellationReason());
    }
}
