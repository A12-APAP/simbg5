package id.ac.ui.cs.apap.simbg5.repository.numbering;

import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InvoiceNumberRepository {

    private final JdbcTemplate jdbc;

    public InvoiceNumberRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String nextInvoiceNumber(int year) {
        var numbers = jdbc.query("""
                insert into invoice_number_counter (invoice_year, last_number) values (?, 1)
                on conflict (invoice_year) do update
                set last_number = invoice_number_counter.last_number + 1
                where invoice_number_counter.last_number < 9999
                returning last_number
                """, (row, index) -> row.getInt(1), year);
        if (numbers.isEmpty()) {
            throw new ConflictException("Kapasitas nomor invoice untuk tahun tersebut telah tercapai");
        }
        return String.format(Locale.ROOT, "INV-MBG-%04d-%04d", year, numbers.getFirst());
    }
}
