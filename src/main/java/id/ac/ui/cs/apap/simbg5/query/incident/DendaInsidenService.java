package id.ac.ui.cs.apap.simbg5.query.incident;

import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface DendaInsidenService {

    List<IncidentResponseDTO> getAllIncidentReports(CurrentUser user);

    IncidentResponseDTO getIncidentReport(CurrentUser user, String id);
}
