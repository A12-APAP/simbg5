/**
 * Clients for other SIMBG services. One interface per downstream service (mocked in unit tests),
 * implemented with {@link id.ac.ui.cs.apap.simbg5.client.RemoteServiceCaller} (timeouts, circuit breaker,
 * HTTP 503 mapping).
 */
package id.ac.ui.cs.apap.simbg5.client;
