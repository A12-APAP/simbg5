package id.ac.ui.cs.apap.simbg5.security;

import java.util.Arrays;
import java.util.Optional;

/**
 * Roles carried in the {@code role} claim of the JWT issued by the Profile service.
 */
public enum Role {
    ADMIN,
    KOORDINATOR_BGN,
    KEPALA_SPPG,
    AHLI_GIZI,
    PETUGAS_SPPG,
    OPERATOR_SEKOLAH;

    public static Optional<Role> fromClaim(String value) {
        return Arrays.stream(values()).filter(role -> role.name().equals(value)).findFirst();
    }

    /** Roles that are bound to one kitchen through the {@code dapurId} claim. */
    public boolean isKitchenScoped() {
        return this == KEPALA_SPPG || this == AHLI_GIZI || this == PETUGAS_SPPG;
    }
}
