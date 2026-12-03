package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.dendainsiden.DendaInsidenResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.query.incident.DendaInsidenService;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CreateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.UpdateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CancelDendaRequestDTO;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/denda")
@PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'OPERATOR_SEKOLAH')")
public class DendaInsidenController {

    private final DendaInsidenService incidentService;
    private final id.ac.ui.cs.apap.simbg5.service.DendaInsidenService dendaInsidenService;

    public DendaInsidenController(DendaInsidenService incidentService,
            @Qualifier("localDendaInsidenService")
            id.ac.ui.cs.apap.simbg5.service.DendaInsidenService dendaInsidenService) {
        this.incidentService = incidentService;
        this.dendaInsidenService = dendaInsidenService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN')")
    public ResponseEntity<BaseResponseDTO<DendaInsidenResponseDTO>> create(CurrentUser user,
            @Valid @RequestBody CreateDendaRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Denda berhasil ditetapkan",
                dendaInsidenService.create(user, request)).toResponseEntity();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN')")
    public BaseResponseDTO<DendaInsidenResponseDTO> update(CurrentUser user, @PathVariable String id,
            @Valid @RequestBody UpdateDendaRequestDTO request) {
        return BaseResponseDTO.ok(dendaInsidenService.update(user, id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN')")
    public BaseResponseDTO<DendaInsidenResponseDTO> cancel(CurrentUser user, @PathVariable String id,
            @Valid @RequestBody CancelDendaRequestDTO request) {
        return BaseResponseDTO.ok(dendaInsidenService.cancel(user, id, request));
    }

    @GetMapping("/insiden")
    public BaseResponseDTO<List<IncidentResponseDTO>> getAllIncidentReports(CurrentUser user) {
        return BaseResponseDTO.ok(incidentService.getAllIncidentReports(user));
    }

    @GetMapping("/insiden/{id}")
    public BaseResponseDTO<IncidentResponseDTO> getIncidentReport(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(incidentService.getIncidentReport(user, id));
    }

    @GetMapping
    public BaseResponseDTO<List<DendaInsidenResponseDTO>> getAllDendaInsiden(CurrentUser user) {
        return BaseResponseDTO.ok(dendaInsidenService.getAll(user));
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<DendaInsidenResponseDTO> getDendaInsiden(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(dendaInsidenService.getDetail(user, id));
    }
}
