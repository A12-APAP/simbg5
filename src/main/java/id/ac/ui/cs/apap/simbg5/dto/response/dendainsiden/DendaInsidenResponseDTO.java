package id.ac.ui.cs.apap.simbg5.dto.response.dendainsiden;

import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record DendaInsidenResponseDTO(String id, String laporanInsidenId, String sekolahId, String jenisDenda,
        BigDecimal nominal, String alasan, String status, OffsetDateTime ditetapkanAt, String ditetapkanBy,
        IncidentResponseDTO laporanInsiden, OffsetDateTime cancelledAt, String cancelledBy, String cancellationReason) {
}
