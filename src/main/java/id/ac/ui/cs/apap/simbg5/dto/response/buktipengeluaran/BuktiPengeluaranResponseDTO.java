package id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

public record BuktiPengeluaranResponseDTO(String id, String claimItemId, String namaFile, String fileUrl,
                                         String tipeFile, String uploadedBy, OffsetDateTime createdAt) {

    public record Download(String namaFile, String tipeFile, byte[] content) {
    }

    public record ListResponse(List<BuktiPengeluaranResponseDTO> documents, UploadPolicy uploadPolicy) {
    }

    public record UploadPolicy(int maxBytes, Set<String> allowedTypes) {
    }
}
