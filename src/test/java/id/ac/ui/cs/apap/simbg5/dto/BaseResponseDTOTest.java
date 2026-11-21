package id.ac.ui.cs.apap.simbg5.dto;

import static org.assertj.core.api.Assertions.assertThat;

import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BaseResponseDTOTest {

    @Test
    void okUsesDefaultMessageAndStatus() {
        BaseResponseDTO<String> response = BaseResponseDTO.ok("data");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.message()).isEqualTo(BaseResponseDTO.DEFAULT_SUCCESS_MESSAGE);
        assertThat(response.data()).isEqualTo("data");
        assertThat(response.timestamp().getOffset()).isEqualTo(ZoneOffset.ofHours(7));
    }

    @Test
    void responseEntityStatusMatchesBodyStatus() {
        var entity = BaseResponseDTO.of(HttpStatus.CREATED, "Dibuat", 1).toResponseEntity();

        assertThat(entity.getStatusCode().value()).isEqualTo(201);
        assertThat(entity.getBody()).isNotNull();
        assertThat(entity.getBody().status()).isEqualTo(201);
    }

    @Test
    void clockUsesJakartaZone() {
        Clock clock = new TimeConfig().clock();

        assertThat(clock.getZone()).isEqualTo(TimeConfig.ZONE);
    }
}
