package id.ac.ui.cs.apap.simbg5.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Set;

public enum ClaimStatus {
    DRAFT,
    DIAJUKAN,
    DIVERIFIKASI,
    DISETUJUI,
    DITOLAK,
    DIBATALKAN;

    public static final Set<ClaimStatus> RESERVING = Set.of(DRAFT, DIAJUKAN, DIVERIFIKASI, DISETUJUI);

    @JsonCreator
    public static ClaimStatus fromJson(String value) {
        return valueOf(value);
    }
}
