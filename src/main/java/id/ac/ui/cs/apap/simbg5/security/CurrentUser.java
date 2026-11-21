package id.ac.ui.cs.apap.simbg5.security;

import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The authenticated account, read from JWT claims. Declare it as a controller method parameter
 * to receive it (see {@link CurrentUserArgumentResolver}).
 *
 * @param id account id from the {@code sub} claim, used for audit columns
 * @param username login name
 * @param nama display name, used for "namaPelaku" style columns
 * @param role authorization role
 * @param dapurId kitchen scope, only present for kitchen-scoped roles
 */
public record CurrentUser(String id, String username, String nama, Role role, String dapurId) {

    public static final String CLAIM_USERNAME = "username";
    public static final String CLAIM_NAMA = "nama";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_DAPUR_ID = "dapurId";

    static final String UNKNOWN_ROLE_MESSAGE = "Role pada token tidak dikenali";

    public static CurrentUser from(Jwt jwt) {
        Role role = Role.fromClaim(jwt.getClaimAsString(CLAIM_ROLE))
                .orElseThrow(() -> new ForbiddenException(UNKNOWN_ROLE_MESSAGE));
        return new CurrentUser(
                jwt.getSubject(),
                jwt.getClaimAsString(CLAIM_USERNAME),
                jwt.getClaimAsString(CLAIM_NAMA),
                role,
                jwt.getClaimAsString(CLAIM_DAPUR_ID));
    }

    public boolean hasRole(Role expected) {
        return role == expected;
    }
}
