package id.ac.ui.cs.apap.simbg5.repository;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Generates SIMBG IDs such as {@code SKL0001} from a PostgreSQL sequence, which stays unique under
 * concurrent requests (unlike "count rows + 1"). Create the sequence in a Flyway script, e.g.
 * {@code CREATE SEQUENCE sekolah_id_seq;}, then call {@code next("SKL", "sekolah_id_seq")}.
 */
@Component
public class SequenceIdGenerator {

    private static final Pattern PREFIX = Pattern.compile("[A-Z]{2,4}");
    private static final Pattern SEQUENCE = Pattern.compile("[a-z][a-z0-9_]{0,62}");

    private final JdbcTemplate jdbcTemplate;

    public SequenceIdGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String next(String prefix, String sequenceName) {
        if (!PREFIX.matcher(prefix).matches() || !SEQUENCE.matcher(sequenceName).matches()) {
            throw new IllegalArgumentException("Invalid ID prefix or sequence name");
        }
        Long value = jdbcTemplate.queryForObject("select nextval(?::regclass)", Long.class, sequenceName);
        if (value == null) {
            throw new IllegalStateException("Sequence returned no value: " + sequenceName);
        }
        return format(prefix, value);
    }

    /** Four digits minimum, as in the specification ({@code SKL0001}); grows past 9999. */
    static String format(String prefix, long value) {
        return prefix + String.format(Locale.ROOT, "%04d", value);
    }
}
