package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoiceDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoiceStatisticResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface InvoiceService {

    List<InvoiceResponseDTO> getAllInvoices(CurrentUser user);

    InvoiceDetailResponseDTO getInvoiceByNumber(CurrentUser user, String invoiceNumber);

    InvoiceDetailResponseDTO createInvoice(CurrentUser user, CreateInvoiceRequestDTO request);

    InvoiceDetailResponseDTO recordPayment(CurrentUser user, String invoiceNumber, RecordPaymentRequestDTO request);

    InvoiceDetailResponseDTO cancelInvoice(CurrentUser user, String invoiceNumber, CancelInvoiceRequestDTO request);

    InvoiceStatisticResponseDTO getStatistics();
}
