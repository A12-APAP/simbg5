package id.ac.ui.cs.apap.simbg5.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import id.ac.ui.cs.apap.simbg5.support.WebMvcSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcSliceTest
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("ADMIN"));
    }

    @Test
    void preservesPayloadsOnStructuredDomainErrors() {
        var handler = new GlobalExceptionHandler(null);
        var data = java.util.Map.of("resourceId", "CLM1");
        for (var error : java.util.List.of(new BadRequestException("invalid", data),
                new ForbiddenException("restricted", data), new NotFoundException("missing", data))) {
            var response = handler.handleApi(error);
            org.assertj.core.api.Assertions.assertThat(response.getStatusCode()).isEqualTo(error.getStatus());
            org.assertj.core.api.Assertions.assertThat(response.getBody().data()).isEqualTo(data);
        }
    }

    @Test
    void mapsApiExceptionWithData() throws Exception {
        mockMvc.perform(authenticated(get("/api/test/conflict")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Data bentrok"))
                .andExpect(jsonPath("$.data.field").value("value"));
    }

    @Test
    void mapsBeanValidationErrorsPerField() throws Exception {
        mockMvc.perform(authenticated(post("/api/test/validate"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nama\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(GlobalExceptionHandler.VALIDATION_FAILED))
                .andExpect(jsonPath("$.data.nama").exists());
    }

    @Test
    void mapsMalformedJsonToBadRequest() throws Exception {
        mockMvc.perform(authenticated(post("/api/test/validate"))
                        .contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(GlobalExceptionHandler.INVALID_REQUEST));
    }

    @Test
    void mapsMissingAndMistypedParametersToBadRequest() throws Exception {
        mockMvc.perform(authenticated(get("/api/test/param")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authenticated(get("/api/test/param").param("value", "abc")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnknownRouteToNotFound() throws Exception {
        mockMvc.perform(authenticated(get("/api/test/does-not-exist")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void mapsWrongMethodToMethodNotAllowed() throws Exception {
        mockMvc.perform(authenticated(put("/api/test/me")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void hidesUnexpectedErrorsBehindGenericMessage() throws Exception {
        mockMvc.perform(authenticated(get("/api/test/boom")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(GlobalExceptionHandler.INTERNAL_ERROR));
    }
}
