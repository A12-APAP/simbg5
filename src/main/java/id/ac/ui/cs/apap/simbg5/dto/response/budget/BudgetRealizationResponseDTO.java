package id.ac.ui.cs.apap.simbg5.dto.response.budget;

import java.math.BigDecimal;
import java.math.BigInteger;

public record BudgetRealizationResponseDTO(BigInteger totalAnggaran, BigInteger totalAlokasi,
                                           BigInteger realisasiAnggaran, BigInteger sisaAnggaran,
                                           BigDecimal persentaseSerapan) {
}
