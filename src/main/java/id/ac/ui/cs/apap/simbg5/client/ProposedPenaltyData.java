package id.ac.ui.cs.apap.simbg5.client;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Internal draft payload pending approval by the MBG2 owner. */
public record ProposedPenaltyData(String id, String incidentId, String sekolahId, String jenisDenda,
                                  BigDecimal nominal, String alasan, String status,
                                  OffsetDateTime ditetapkanAt, String ditetapkanBy) {
}
