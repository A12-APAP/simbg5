package id.ac.ui.cs.apap.simbg5.dto.response.dashboard;

import java.math.BigInteger;

public record DashboardResponseDTO(long schoolCount, BigInteger totalBudgetAmount, long invoiceCount,
                                   BigInteger totalInvoiceAmount) {
}
