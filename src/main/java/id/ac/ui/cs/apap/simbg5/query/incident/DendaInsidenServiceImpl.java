package id.ac.ui.cs.apap.simbg5.query.incident;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class DendaInsidenServiceImpl implements DendaInsidenService {

    private final Mbg2Client mbg2;

    public DendaInsidenServiceImpl(Mbg2Client mbg2) {
        this.mbg2 = mbg2;
    }

    @Override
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

    @Override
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
