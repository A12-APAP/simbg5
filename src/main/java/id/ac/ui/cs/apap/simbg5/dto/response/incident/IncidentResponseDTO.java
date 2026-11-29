package id.ac.ui.cs.apap.simbg5.dto.response.incident;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IncidentResponseDTO(String id, String sekolahId, String namaSekolah, LocalDate tanggalKejadian,
                                  String jenis, String tingkatKeparahan, String deskripsi, String status) {
}
