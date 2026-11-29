package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.query.incident.DendaInsidenServiceImpl;
import id.ac.ui.cs.apap.simbg5.query.incident.DendaInsidenService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DendaInsidenServiceTest {

    private static final CurrentUser OPERATOR =
            new CurrentUser("OP1", "operator", "Operator", Role.OPERATOR_SEKOLAH, null);
    private static final CurrentUser ADMIN = new CurrentUser("ADMIN", "admin", "Admin", Role.ADMIN, null);
    private final Mbg2Client mbg2 = mock(Mbg2Client.class);
    private final DendaInsidenService service = new DendaInsidenServiceImpl(mbg2);

    @Test
    void scopesOperatorToSchoolsReturnedForTheirAuthenticatedId() {
        var own = new IncidentResponseDTO("1", "SKL1", null, null, null, null, null, null);
        var others = new IncidentResponseDTO("2", "SKL2", null, null, null, null, null, null);
        when(mbg2.listSchoolsForOperator(OPERATOR.id())).thenReturn(List.of(new SchoolResponseDTO("SKL1", "", "", "")));
        when(mbg2.listIncidents()).thenReturn(List.of(own, others));
        when(mbg2.findIncident("1")).thenReturn(Optional.of(own));
        when(mbg2.findIncident("2")).thenReturn(Optional.of(others));
        assertThat(service.getAllIncidentReports(OPERATOR)).containsExactly(own);
        assertThat(service.getIncidentReport(OPERATOR, "1")).isEqualTo(own);
        assertThatThrownBy(() -> service.getIncidentReport(OPERATOR, "2")).isInstanceOf(NotFoundException.class);
        assertThat(service.getAllIncidentReports(ADMIN)).hasSize(2);
        assertThat(service.getIncidentReport(ADMIN, "2")).isEqualTo(others);
    }

    @Test
    void preservesProviderFailureAndMissingIncident() {
        assertThat(service.getAllIncidentReports(OPERATOR)).isEmpty();
        assertThatThrownBy(() -> service.getIncidentReport(ADMIN, "missing")).isInstanceOf(NotFoundException.class);
        when(mbg2.listIncidents()).thenThrow(new ServiceUnavailableException("MBG2 offline"));
        assertThatThrownBy(() -> service.getAllIncidentReports(ADMIN)).isInstanceOf(ServiceUnavailableException.class);
    }
}
