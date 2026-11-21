package id.ac.ui.cs.apap.simbg5.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OpenApiConfigTest {

    private final OpenApiConfig config = new OpenApiConfig();

    @Test
    void documentsBothAuthenticationSchemes() {
        var openApi = config.openApi("simbg5");

        assertThat(openApi.getInfo().getTitle()).isEqualTo("simbg5 API");
        assertThat(openApi.getComponents().getSecuritySchemes())
                .containsKeys(OpenApiConfig.BEARER, OpenApiConfig.API_KEY);
    }

    @Test
    void separatesPublicAndInternalGroups() {
        assertThat(config.publicApi().getGroup()).isEqualTo("public");
        assertThat(config.publicApi().getPathsToExclude()).containsExactly("/api/internal/**");
        assertThat(config.internalApi().getPathsToMatch()).containsExactly("/api/internal/**");
        assertThat(config.internalApi().getOperationCustomizers()).hasSize(1);
    }
}
