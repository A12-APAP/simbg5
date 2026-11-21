package id.ac.ui.cs.apap.simbg5.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Shared security settings. Values come from {@code JWT_SECRET} and {@code API_KEY} in {@code .env}.
 *
 * @param jwtSecret HS256 secret shared with the Profile service (at least 32 characters)
 * @param apiKey shared key expected in the {@code X-API-KEY} header of {@code /api/internal/**}
 * @param unauthorizedMessage message for HTTP 401 on public endpoints
 * @param forbiddenMessage message for HTTP 403 on public endpoints
 * @param internalUnauthorizedMessage message for HTTP 401 on internal endpoints
 * @param extraPublicPaths service-specific paths reachable without a token (e.g. Profile's login)
 */
@Validated
@ConfigurationProperties(prefix = "simbg.security")
public record SecurityProperties(
        @NotBlank @Size(min = 32) String jwtSecret,
        @NotBlank String apiKey,
        @NotBlank String unauthorizedMessage,
        @NotBlank String forbiddenMessage,
        @NotBlank String internalUnauthorizedMessage,
        List<String> extraPublicPaths) {

    public SecurityProperties {
        extraPublicPaths = extraPublicPaths == null ? List.of() : List.copyOf(extraPublicPaths);
    }
}
