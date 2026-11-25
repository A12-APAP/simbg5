package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ClaimMigrationIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void upgradesV3WithoutRewritingSubmittedClaimsOrTheirHistory() {
        String schema = "claim_v3_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create schema " + schema);
        migrate(schema, "V1__create_anggaran.sql", "V2__create_budget_component.sql", "V3__create_claim.sql");
        jdbc.update("""
                insert into %s.anggaran
                    (id, sekolah_id, start_period, end_period, total_anggaran, status, created_at, updated_at)
                values ('ANG1', 'SKL1', current_date, current_date, 100, 'AKTIF', current_timestamp, current_timestamp)
                """.formatted(schema));
        jdbc.update("""
                insert into %s.budget_component (id, anggaran_id, material_id, component_name, allocated_amount,
                    max_rate, rate_basis, created_at, updated_at)
                values ('BGC1', 'ANG1', 'MAT1', 'Material', 100, 10, 'TOTAL', current_timestamp, current_timestamp)
                """.formatted(schema));
        jdbc.update("""
                insert into %s.claim (id, anggaran_id, claim_date, total_claim, status, submitted_by,
                    submitted_at, rejection_count, created_at, updated_at)
                values ('CLM1', 'ANG1', current_date, 10, 'DIAJUKAN', 'ADMIN1', current_timestamp,
                    0, current_timestamp, current_timestamp)
                """.formatted(schema));
        jdbc.update("""
                insert into %s.claim_item (id, claim_id, anggaran_id, budget_component_id, description,
                    quantity, unit_price, amount)
                values ('CLI1', 'CLM1', 'ANG1', 'BGC1', 'Item', 1, 10, 10)
                """.formatted(schema));
        jdbc.update("""
                insert into %s.claim_status_log (claim_id, status, actor_id, occurred_at)
                select id, status, submitted_by, submitted_at from %s.claim
                """.formatted(schema, schema));
        String claims = "select * from " + schema + ".claim";
        String history = "select * from " + schema + ".claim_status_log";
        String items = "select * from " + schema + ".claim_item";
        var existingClaim = jdbc.queryForMap(claims);
        var existingHistory = jdbc.queryForMap(history);
        var existingItem = jdbc.queryForMap(items);

        migrate(schema, "V4__claim_draft_workflow.sql");

        assertThat(jdbc.queryForMap(claims)).isEqualTo(existingClaim);
        assertThat(jdbc.queryForMap(history)).isEqualTo(existingHistory);
        assertThat(jdbc.queryForMap(items)).isEqualTo(existingItem);
        assertThat(jdbc.update("""
                insert into %s.claim (id, anggaran_id, claim_date, total_claim, status, submitted_by,
                    rejection_count, created_at, updated_at)
                values ('CLM2', 'ANG1', current_date, 0, 'DRAFT', 'ADMIN1', 0, current_timestamp, current_timestamp)
                """.formatted(schema))).isEqualTo(1);
        assertThat(jdbc.queryForObject("select success from flyway_schema_history where version = '4'", Boolean.class))
                .isTrue();
    }

    private void migrate(String schema, String... scripts) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            String originalSchema = connection.getSchema();
            connection.setSchema(schema);
            try {
                for (String script : scripts) {
                    ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/" + script));
                }
            } finally {
                connection.setSchema(originalSchema);
            }
            return null;
        });
    }
}
