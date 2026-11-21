package id.ac.ui.cs.apap.simbg5.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class CurrentUserTest {

    private static Jwt.Builder jwt(String role) {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("USR0007").claim("username", "petugas").claim("nama", "Dewi Petugas")
                .claim("role", role).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
    }

    @Test
    void readsAllClaims() {
        CurrentUser user = CurrentUser.from(jwt("PETUGAS_SPPG").claim("dapurId", "DPR0002").build());

        assertThat(user.id()).isEqualTo("USR0007");
        assertThat(user.username()).isEqualTo("petugas");
        assertThat(user.nama()).isEqualTo("Dewi Petugas");
        assertThat(user.dapurId()).isEqualTo("DPR0002");
        assertThat(user.hasRole(Role.PETUGAS_SPPG)).isTrue();
        assertThat(user.hasRole(Role.ADMIN)).isFalse();
    }

    @Test
    void allowsMissingDapurIdForGlobalRoles() {
        CurrentUser user = CurrentUser.from(jwt("KOORDINATOR_BGN").build());

        assertThat(user.dapurId()).isNull();
        assertThat(user.role().isKitchenScoped()).isFalse();
    }

    @Test
    void rejectsUnknownRole() {
        assertThatThrownBy(() -> CurrentUser.from(jwt("SUPERUSER").build()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage(CurrentUser.UNKNOWN_ROLE_MESSAGE);
    }

    @Test
    void marksKitchenScopedRoles() {
        assertThat(Role.KEPALA_SPPG.isKitchenScoped()).isTrue();
        assertThat(Role.AHLI_GIZI.isKitchenScoped()).isTrue();
        assertThat(Role.OPERATOR_SEKOLAH.isKitchenScoped()).isFalse();
        assertThat(Role.fromClaim(null)).isEmpty();
    }

    @Test
    void resolverReturnsNullWithoutJwtAuthentication() throws NoSuchMethodException {
        SecurityContextHolder.clearContext();
        var resolver = new CurrentUserArgumentResolver();
        var method = CurrentUserTest.class.getDeclaredMethod("sample", CurrentUser.class, String.class);

        assertThat(resolver.supportsParameter(new MethodParameter(method, 0))).isTrue();
        assertThat(resolver.supportsParameter(new MethodParameter(method, 1))).isFalse();
        assertThat(resolver.resolveArgument(new MethodParameter(method, 0), null, null, null)).isNull();
    }

    @SuppressWarnings("unused")
    private void sample(CurrentUser user, String other) {
        // signature used by resolverReturnsNullWithoutJwtAuthentication
    }
}
