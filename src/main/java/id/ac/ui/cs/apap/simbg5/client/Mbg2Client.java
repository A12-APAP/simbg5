package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import java.util.List;
import java.util.Optional;

public interface Mbg2Client {

    List<SchoolResponseDTO> listSekolah();

    Optional<SchoolResponseDTO> findSekolah(String id);

    List<SchoolResponseDTO> listSchoolsForOperator(String operatorId);

    List<IncidentResponseDTO> listIncidents();

    Optional<IncidentResponseDTO> findIncident(String id);

    List<ProposedPenaltyData> listPenalties();

    Optional<ProposedPenaltyData> findPenalty(String id);
}
