package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.response.dendainsiden.DendaInsidenResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CreateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.UpdateDendaRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden.CancelDendaRequestDTO;
import java.util.List;

public interface DendaInsidenService {

    List<DendaInsidenResponseDTO> getAll(CurrentUser user);

    DendaInsidenResponseDTO getDetail(CurrentUser user, String id);
    DendaInsidenResponseDTO create(CurrentUser user, CreateDendaRequestDTO request);

    DendaInsidenResponseDTO update(CurrentUser user, String id, UpdateDendaRequestDTO request);

    DendaInsidenResponseDTO cancel(CurrentUser user, String id, CancelDendaRequestDTO request);
}
