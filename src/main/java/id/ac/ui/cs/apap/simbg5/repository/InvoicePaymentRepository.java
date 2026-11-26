package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.InvoicePayment;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoicePaymentRepository extends JpaRepository<InvoicePayment, String> {

    List<InvoicePayment> findByInvoiceNumberOrderByRecordedAtAscIdAsc(String invoiceNumber);

    boolean existsByInvoiceNumberAndTransactionReference(String invoiceNumber, String transactionReference);

    @Query("""
            select p.invoiceNumber as invoiceNumber, sum(p.amount) as paidAmount
            from InvoicePayment p where p.invoiceNumber in :numbers group by p.invoiceNumber
            """)
    List<PaymentTotal> getPaymentTotals(@Param("numbers") Collection<String> invoiceNumbers);

    interface PaymentTotal {
        String getInvoiceNumber();

        long getPaidAmount();
    }
}
