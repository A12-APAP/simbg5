package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.query.incident.DendaInsidenService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/denda/insiden")
@PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'OPERATOR_SEKOLAH')")
public class DendaInsidenController {

    private final DendaInsidenService dendaInsidenService;

    public DendaInsidenController(DendaInsidenService dendaInsidenService) {
        this.dendaInsidenService = dendaInsidenService;
    }

    @GetMapping
    public BaseResponseDTO<List<IncidentResponseDTO>> getAllIncidentReports(CurrentUser user) {
        return BaseResponseDTO.ok(dendaInsidenService.getAllIncidentReports(user));
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<IncidentResponseDTO> getIncidentReport(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(dendaInsidenService.getIncidentReport(user, id));
    }
}
