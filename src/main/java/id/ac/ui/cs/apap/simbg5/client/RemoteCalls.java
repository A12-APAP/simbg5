package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.util.function.Supplier;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/**
 * Converts connection failures, timeouts and 5xx answers of another service into HTTP 503.
 * 4xx answers (for example 404) are left to the caller because their meaning is feature specific.
 */
public final class RemoteCalls {

    private RemoteCalls() {
    }

    public static <T> T call(String unavailableMessage, Supplier<T> call) {
        try {
            return call.get();
        } catch (ResourceAccessException | HttpServerErrorException ex) {
            throw new ServiceUnavailableException(unavailableMessage, ex);
        }
    }
}
