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

    boolean existsByClaim_Id(String claimId);

    List<PaymentInvoice> findAllByOrderByCreatedAtDescInvoiceNumberDesc();

    List<PaymentInvoice> findByClaim_SubmittedByOrderByCreatedAtDescInvoiceNumberDesc(String submittedBy);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from PaymentInvoice i where i.invoiceNumber = :number")
    Optional<PaymentInvoice> findByNumberForUpdate(@Param("number") String invoiceNumber);
}
