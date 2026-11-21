package id.ac.ui.cs.apap.simbg5.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SequenceIdGeneratorTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final SequenceIdGenerator generator = new SequenceIdGenerator(jdbcTemplate);

    @Test
    void formatsTheNextSequenceValueWithPrefix() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("sekolah_id_seq"))).thenReturn(7L);

        assertThat(generator.next("SKL", "sekolah_id_seq")).isEqualTo("SKL0007");
    }

    @Test
    void growsPastFourDigits() {
        assertThat(SequenceIdGenerator.format("PGR", 12345)).isEqualTo("PGR12345");
    }

    @Test
    void rejectsUnsafeNamesWithoutQuerying() {
        assertThatThrownBy(() -> generator.next("skl", "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> generator.next("SKL", "x; drop table y")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void failsWhenTheSequenceReturnsNothing() {
        assertThatThrownBy(() -> generator.next("SKL", "sekolah_id_seq")).isInstanceOf(IllegalStateException.class);
    }
}
