package id.ac.ui.cs.apap.simbg5.repository.ledger;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InvoicePaymentRepository {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    public InvoicePaymentRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate namedJdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = namedJdbc;
    }

    public void save(InvoicePayment payment) {
        jdbc.update("""
                insert into invoice_payment
                    (id, invoice_number, amount, payment_date, transaction_reference, recorded_by, recorded_at)
                values (?, ?, ?, ?, ?, ?, ?)
                """, payment.id(), payment.invoiceNumber(), payment.amount(), payment.paymentDate(),
                payment.transactionReference(), payment.recordedBy(), payment.recordedAt());
    }

    public List<InvoicePayment> findByInvoiceNumberOrderByRecordedAtAscIdAsc(String invoiceNumber) {
        return jdbc.query("""
                select id, invoice_number, amount, payment_date, transaction_reference, recorded_by, recorded_at
                from invoice_payment where invoice_number = ? order by recorded_at, id
                """, (row, index) -> new InvoicePayment(row.getString("id"), row.getString("invoice_number"),
                row.getLong("amount"), row.getObject("payment_date", LocalDate.class),
                row.getString("transaction_reference"), row.getString("recorded_by"),
                row.getObject("recorded_at", OffsetDateTime.class)), invoiceNumber);
    }

    public boolean existsByInvoiceNumberAndTransactionReference(String invoiceNumber, String reference) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (select 1 from invoice_payment where invoice_number = ? and transaction_reference = ?)
                """, Boolean.class, invoiceNumber, reference));
    }

    public List<PaymentTotal> getPaymentTotals(Collection<String> invoiceNumbers) {
        return namedJdbc.query("""
                select invoice_number, sum(amount) as paid
                from invoice_payment where invoice_number in (:numbers) group by invoice_number
                """, new MapSqlParameterSource("numbers", invoiceNumbers),
                (row, index) -> new PaymentTotal(row.getString("invoice_number"),
                        row.getBigDecimal("paid").longValueExact()));
    }

    public BigInteger getPaidAmountForBudgets(List<String> budgetIds, LocalDate from, LocalDate to) {
        var filters = new MapSqlParameterSource("budgetIds", budgetIds).addValue("from", from).addValue("to", to);
        return namedJdbc.queryForObject("""
                select coalesce(sum(p.amount), 0)
                from invoice_payment p join payment_invoice i on i.invoice_number = p.invoice_number
                join claim c on c.id = i.claim_id
                where c.anggaran_id in (:budgetIds) and i.cancelled_at is null
                    and p.payment_date >= coalesce(:from, p.payment_date)
                    and p.payment_date <= coalesce(:to, p.payment_date)
                """, filters, BigDecimal.class).toBigIntegerExact();
    }

    public record PaymentTotal(String invoiceNumber, long paidAmount) {
    }
}
