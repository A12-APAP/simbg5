package id.ac.ui.cs.apap.simbg5.observability;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Request ID conventions shared by the filter, the logs and the outgoing service clients.
 */
public final class RequestIds {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private RequestIds() {
    }

    /** Keeps a well-formed incoming ID (so one request can be followed across services), else creates one. */
    public static String resolve(String incoming) {
        if (incoming != null && SAFE_ID.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }
}
