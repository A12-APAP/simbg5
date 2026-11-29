package id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice;

import java.util.List;

public record InvoiceStatisticResponseDTO(List<ClaimStatusStatisticDTO> claimsByStatus,
        List<InvoicePeriodStatisticDTO> invoiceStatistics) {
}
