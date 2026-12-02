package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.PaymentInvoice;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentInvoiceRepository extends JpaRepository<PaymentInvoice, String> {

    String HAS_ACTUAL_SUBMITTER = """
            (select entry.actor_id from claim_status_log entry
                where entry.claim_id = invoice.claim_id and entry.status = 'DIAJUKAN'
                order by entry.id desc limit 1) = :actorId
            """;

    boolean existsByClaim_Id(String claimId);

    List<PaymentInvoice> findAllByOrderByCreatedAtDescInvoiceNumberDesc();

    @Query(value = "select invoice.* from payment_invoice invoice where " + HAS_ACTUAL_SUBMITTER
            + "order by invoice.created_at desc, invoice.invoice_number desc", nativeQuery = true)
    List<PaymentInvoice> findAllByActualSubmitter(@Param("actorId") String actorId);

    @Query(value = "select invoice.* from payment_invoice invoice where invoice.invoice_number = :number and "
            + HAS_ACTUAL_SUBMITTER, nativeQuery = true)
    Optional<PaymentInvoice> findByNumberAndActualSubmitter(@Param("number") String invoiceNumber,
                                                           @Param("actorId") String actorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from PaymentInvoice i where i.invoiceNumber = :number")
    Optional<PaymentInvoice> findByNumberForUpdate(@Param("number") String invoiceNumber);
}
