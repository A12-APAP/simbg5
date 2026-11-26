package id.ac.ui.cs.apap.simbg5;

import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;

final class PostgresLockProbe {

    private PostgresLockProbe() {
    }

    static boolean waitForBudgetLock(JdbcTemplate jdbc) throws InterruptedException {
        long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < until) {
            jdbc.execute("select pg_stat_clear_snapshot()");
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    select exists (select 1 from pg_stat_activity
                    where datname = current_database() and wait_event_type = 'Lock'
                    and query like '%from anggaran%' and query like '%for%update%')
                    """, Boolean.class))) {
                return true;
            }
            Thread.sleep(25);
        }
        return false;
    }
}
