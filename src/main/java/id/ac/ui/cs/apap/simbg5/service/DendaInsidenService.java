package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class DendaInsidenService {

    private final Mbg2Client mbg2;

    public DendaInsidenService(Mbg2Client mbg2) {
        this.mbg2 = mbg2;
    }

    public List<IncidentResponseDTO> getAllIncidentReports(CurrentUser user) {
        if (!user.hasRole(Role.OPERATOR_SEKOLAH)) {
            return mbg2.listIncidents();
        }
        Set<String> schoolIds = findOperatorSchools(user);
        if (schoolIds.isEmpty()) {
            return List.of();
        }
        return mbg2.listIncidents().stream().filter(report -> schoolIds.contains(report.sekolahId())).toList();
    }

    public IncidentResponseDTO getIncidentReport(CurrentUser user, String id) {
        return mbg2.findIncident(id)
                .filter(report -> !user.hasRole(Role.OPERATOR_SEKOLAH)
                        || findOperatorSchools(user).contains(report.sekolahId()))
                .orElseThrow(() -> new NotFoundException("Laporan insiden tidak ditemukan"));
    }

    private Set<String> findOperatorSchools(CurrentUser user) {
        return mbg2.listSchoolsForOperator(user.id()).stream().map(SchoolResponseDTO::id).collect(Collectors.toSet());
    }
}
