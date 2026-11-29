package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceDashboardTotals;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceStatisticResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface PaymentInvoiceService {

    InvoiceDashboardTotals getDashboardTotals(CurrentUser user);

    List<InvoiceResponseDTO> getAllInvoices(CurrentUser user);

    InvoiceDetailResponseDTO getInvoiceByNumber(CurrentUser user, String invoiceNumber);

    InvoiceDetailResponseDTO createInvoice(CurrentUser user, CreateInvoiceRequestDTO request);

    InvoiceDetailResponseDTO recordPayment(CurrentUser user, String invoiceNumber, RecordPaymentRequestDTO request);

    InvoiceDetailResponseDTO cancelInvoice(CurrentUser user, String invoiceNumber, CancelInvoiceRequestDTO request);

    InvoiceStatisticResponseDTO getStatistics();
}
