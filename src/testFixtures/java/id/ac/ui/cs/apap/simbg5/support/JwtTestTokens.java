package id.ac.ui.cs.apap.simbg5.support;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Issues HS256 tokens shaped like the ones from the Profile service, for tests only.
 * The secret and API key match {@code application-test.yml}.
 */
public final class JwtTestTokens {

    public static final String SECRET = "test-only-jwt-secret-for-simbg-0123456789";
    public static final String API_KEY = "test-only-api-key";
    public static final String USER_ID = "USR0001";
    public static final String DAPUR_ID = "DPR0001";

    private JwtTestTokens() {
    }

    public static String bearer(String role) {
        return bearer(claims(role));
    }

    public static String bearer(Map<String, Object> claims) {
        return "Bearer " + token(claims, Instant.now().plusSeconds(3600), SECRET);
    }

    public static Map<String, Object> claims(String role) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", USER_ID);
        claims.put("username", "tester");
        claims.put("nama", "Test User");
        claims.put("role", role);
        claims.put("dapurId", DAPUR_ID);
        return claims;
    }

    public static String token(Map<String, Object> claims, Instant expiresAt, String secret) {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var builder = JwtClaimsSet.builder().issuedAt(expiresAt.minusSeconds(7200)).expiresAt(expiresAt);
        claims.forEach(builder::claim);
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, builder.build())).getTokenValue();
    }
}
