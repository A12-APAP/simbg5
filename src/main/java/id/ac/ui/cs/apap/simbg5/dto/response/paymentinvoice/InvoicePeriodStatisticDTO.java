package id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice;

import java.math.BigInteger;

public record InvoicePeriodStatisticDTO(String status, long invoiceCount, BigInteger totalAmount) {
}
