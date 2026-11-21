package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

class RemoteCallsTest {

    private static final String MESSAGE = "Layanan contoh tidak tersedia";

    @Test
    void returnsResultOfSuccessfulCall() {
        assertThat(RemoteCalls.call(MESSAGE, () -> "ok")).isEqualTo("ok");
    }

    @Test
    void mapsConnectionFailureAndTimeoutTo503() {
        assertThatThrownBy(() -> RemoteCalls.call(MESSAGE, () -> {
            throw new ResourceAccessException("timeout");
        }))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage(MESSAGE)
                .satisfies(ex -> assertThat(((ServiceUnavailableException) ex).getStatus())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void mapsServerErrorTo503() {
        assertThatThrownBy(() -> RemoteCalls.call(MESSAGE, () -> {
            throw new HttpServerErrorException(HttpStatus.BAD_GATEWAY);
        })).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void leavesClientErrorsToTheCaller() {
        assertThatThrownBy(() -> RemoteCalls.call(MESSAGE, () -> {
            throw new HttpClientErrorException(HttpStatus.NOT_FOUND);
        })).isInstanceOf(HttpClientErrorException.class);
    }
}
