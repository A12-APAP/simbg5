package id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.math.BigInteger;

public record ClaimStatusStatisticDTO(ClaimStatus status, long claimCount, BigInteger totalAmount) {
}
