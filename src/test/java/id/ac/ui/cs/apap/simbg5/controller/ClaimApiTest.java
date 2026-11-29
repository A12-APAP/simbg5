package id.ac.ui.cs.apap.simbg5.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.config.CorsProperties;
import id.ac.ui.cs.apap.simbg5.config.JwtConfig;
import id.ac.ui.cs.apap.simbg5.config.SecurityConfig;
import id.ac.ui.cs.apap.simbg5.config.WebConfig;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.security.BaseResponseWriter;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import id.ac.ui.cs.apap.simbg5.service.ClaimItemService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ClaimController.class)
@Import({SecurityConfig.class, JwtConfig.class, WebConfig.class, BaseResponseWriter.class})
@EnableConfigurationProperties({SecurityProperties.class, CorsProperties.class})
@ActiveProfiles("test")
class ClaimApiTest {

    private static final String CLAIM = "/api/claim";
    private static final String ID = "CLM0001";
    private static final String ITEM_PATH = CLAIM + "/" + ID + "/item/CLI1";
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String ADMIN = JwtTestTokens.bearer("ADMIN");
    private static final String COORDINATOR = JwtTestTokens.bearer("KOORDINATOR_BGN");
    private static final String HEAD = JwtTestTokens.bearer("KEPALA_SPPG");
    private static final String ITEM = """
            {"budgetComponentId":"BGC1","description":"Test","quantity":2,"unitPrice":10}
            """;
    private static final String DRAFT = """
            {"anggaranId":"ANG1","claimDate":"2026-11-26"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClaimService claims;
    @MockitoBean
    private ClaimItemService items;

    @Test
    void usesExistingJwtRoleRules() throws Exception {
        mvc.perform(get(CLAIM)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mvc.perform(get(CLAIM).header(AUTH, JwtTestTokens.bearer("AHLI_GIZI"))).andExpect(status().isForbidden());
        mvc.perform(post(CLAIM).header(AUTH, COORDINATOR).contentType(MediaType.APPLICATION_JSON)
                        .content(DRAFT))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        changeStatus(HEAD, "DISETUJUI").andExpect(status().isForbidden());
        changeStatus(HEAD, "DITOLAK").andExpect(status().isForbidden());
        changeStatus(COORDINATOR, "DIAJUKAN").andExpect(status().isForbidden());
        verifyNoInteractions(claims);
    }

    @Test
    void deleteRequiresTheSameRolesAsItemEditing() throws Exception {
        mvc.perform(delete(ITEM_PATH)).andExpect(status().isUnauthorized());
        mvc.perform(delete(ITEM_PATH).header(AUTH, COORDINATOR)).andExpect(status().isForbidden());
        verifyNoInteractions(claims);

        mvc.perform(delete(ITEM_PATH).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        mvc.perform(delete(ITEM_PATH).header(AUTH, HEAD)).andExpect(status().isOk());
        var user = ArgumentCaptor.forClass(CurrentUser.class);
        verify(items, times(2)).deleteItem(user.capture(), eq(ID), eq("CLI1"));
        assertThat(user.getAllValues()).allSatisfy(caller -> assertThat(caller.id()).isEqualTo(JwtTestTokens.USER_ID));
    }

    @Test
    void validatesHeaderItemAndStatusPayloads() throws Exception {
        mvc.perform(post(CLAIM).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"anggaranId\":\"ANG1\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(CLAIM).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(DRAFT.replace("\"anggaranId\"", "\"items\":[],\"anggaranId\"")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(CLAIM + "/" + ID + "/item").header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(ITEM.replace("\"quantity\":2", "\"quantity\":0")))
                .andExpect(status().isBadRequest());
        changeStatus(COORDINATOR, "UNKNOWN").andExpect(status().isBadRequest());
        mvc.perform(post(CLAIM).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(DRAFT.replace("\"anggaranId\"", "\"pesananId\":\"test-order\",\"anggaranId\"")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(claims);
    }

    @Test
    void rejectsUndocumentedFieldsBeforeEditingClaimOrAddingItems() throws Exception {
        mvc.perform(put(CLAIM + "/" + ID).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claimDate\":\"2026-11-26\",\"submittedBy\":\"other\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(CLAIM + "/" + ID + "/item").header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(ITEM.replace("\"quantity\"", "\"amount\":1,\"quantity\"")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(claims, items);
    }

    @ParameterizedTest
    @EnumSource(value = ClaimStatus.class, names = {"DRAFT", "DIBATALKAN"})
    void routesOwnerTransitionsThroughTheSubmitterRoles(ClaimStatus target) throws Exception {
        changeStatus(COORDINATOR, target.name()).andExpect(status().isForbidden());
        changeStatus(ADMIN, target.name()).andExpect(status().isOk());
        changeStatus(HEAD, target.name()).andExpect(status().isOk());
        verify(claims, times(2)).changeStatus(any(), eq(ID), eq(new ChangeClaimStatusRequestDTO(target, null)));
    }

    @Test
    void verificationRequiresAProcessorRole() throws Exception {
        changeStatus(HEAD, "DIVERIFIKASI").andExpect(status().isForbidden());
        changeStatus(ADMIN, "DIVERIFIKASI").andExpect(status().isOk());
        changeStatus(COORDINATOR, "DIVERIFIKASI").andExpect(status().isOk());
        verify(claims, times(2)).changeStatus(any(), eq(ID),
                eq(new ChangeClaimStatusRequestDTO(ClaimStatus.DIVERIFIKASI, null)));
    }

    @Test
    void bindsWorkflowAndItemRoutesAndPassesJwtIdentity() throws Exception {
        mvc.perform(get(CLAIM).header(AUTH, HEAD)).andExpect(status().isOk());
        mvc.perform(get(CLAIM + "/" + ID).header(AUTH, COORDINATOR)).andExpect(status().isOk());
        mvc.perform(post(CLAIM).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(DRAFT))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value(201));
        mvc.perform(put(CLAIM + "/" + ID).header(AUTH, ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claimDate\":\"2026-11-26\"}")).andExpect(status().isOk());
        mvc.perform(post(CLAIM + "/" + ID + "/item").header(AUTH, ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content(ITEM)).andExpect(status().isCreated());
        mvc.perform(put(CLAIM + "/" + ID + "/item/CLI1").header(AUTH, HEAD)
                        .contentType(MediaType.APPLICATION_JSON).content(ITEM)).andExpect(status().isOk());
        changeStatus(ADMIN, "DIAJUKAN").andExpect(status().isOk());
        changeStatus(HEAD, "DIAJUKAN").andExpect(status().isOk());
        changeStatus(COORDINATOR, "DISETUJUI").andExpect(status().isOk());
        changeStatus(ADMIN, "DITOLAK").andExpect(status().isOk());
        var user = ArgumentCaptor.forClass(CurrentUser.class);
        verify(claims).createClaim(user.capture(), any());
        assertThat(user.getValue().id()).isEqualTo(JwtTestTokens.USER_ID);
        verify(claims).changeStatus(any(), eq(ID), eq(new ChangeClaimStatusRequestDTO(ClaimStatus.DISETUJUI, null)));
    }

    private org.springframework.test.web.servlet.ResultActions changeStatus(String token, String status)
            throws Exception {
        return mvc.perform(patch(CLAIM + "/" + ID + "/status").header(AUTH, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }
}
