package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.fleetsync.support.AbstractWebIntegrationTest;

/** PRD-01 §12: casos 1–6 y flujos de sesión. */
class AuthControllerIT extends AbstractWebIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    // ------------------------------------------------------------------ login

    @Test
    void login_validCredentials_returnsTokensAndPermissions() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", "  OPERADOR@fleetsync.com ", "password", SEED_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("OPERADOR"))
                .andExpect(jsonPath("$.user.permissions", hasItem("contract.approve")))
                .andExpect(jsonPath("$.user.permissions", not(hasItem("user.create"))))
                .andExpect(jsonPath("$.user.clientId").value(nullValue()));
    }

    @Test
    void login_wrongPassword_returnsGeneric401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", FINANZAS, "password", "Incorrecta123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas."));
    }

    @Test
    void login_unknownEmail_returnsSameGeneric401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", "nadie@fleetsync.com", "password", "Incorrecta123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void login_fiveFailures_locksAccountEvenWithCorrectPassword() throws Exception {
        Session client = registerClient();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json("email", client.email(), "password", "Incorrecta123")))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", client.email(), "password", "Clave2026")))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("ACCOUNT_TEMPORARILY_LOCKED"))
                .andExpect(header().exists("Retry-After"));
    }

    // ------------------------------------------------------------------ autorización

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withoutPermission_returns403() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/users"), login(OPERADOR)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void protectedEndpoint_withPermission_returns200() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/users"), login(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void protectedEndpoint_withMalformedToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer no.es.un.jwt"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ refresh y logout

    @Test
    void refresh_rotatesTokenAndRejectsReuse() throws Exception {
        Session session = registerClient();

        String body = mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", session.refreshToken())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String rotated = com.jayway.jsonpath.JsonPath.read(body, "$.refreshToken");
        assertThat(rotated).isNotEqualTo(session.refreshToken());

        // Reutilizar el token anterior revoca todas las sesiones del usuario
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", session.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", rotated)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logout_invalidatesAccessAndRefreshTokens() throws Exception {
        Session session = registerClient();

        mockMvc.perform(withToken(post("/api/v1/auth/logout"), session).contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", session.refreshToken())))
                .andExpect(status().isNoContent());

        mockMvc.perform(withToken(get("/api/v1/auth/me"), session)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", session.refreshToken())))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ registro

    @Test
    void register_createsClientAccountWithClientRole() throws Exception {
        Session session = registerClient();

        mockMvc.perform(withToken(get("/api/v1/auth/me"), session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CLIENTE"))
                .andExpect(jsonPath("$.clientId").isNotEmpty())
                .andExpect(jsonPath("$.profileComplete").value(false))
                .andExpect(jsonPath("$.permissions", hasItem("contract.request")));
    }

    @Test
    void register_sendingAdminRole_isIgnored() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Intruso", "documentType", "DNI", "documentNumber", "77665544",
                                "email", "intruso@test.com", "password", "Clave2026",
                                "passwordConfirmation", "Clave2026", "role", "ADMINISTRADOR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CLIENTE"));
    }

    @Test
    void register_existingClientWithoutAccountAndSameEmail_linksIt() throws Exception {
        // Ana Quispe (DNI 47712398) existe en el seed sin cuenta
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Ana Quispe", "documentType", "DNI", "documentNumber", "47712398",
                                "email", "ana@mail.com", "password", "Clave2026", "passwordConfirmation", "Clave2026")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.profileComplete").value(true));

        long clients = jdbcClient.sql("SELECT count(*) FROM client WHERE document_number = '47712398'")
                .query(Long.class).single();
        assertThat(clients).isEqualTo(1);
    }

    @Test
    void register_documentOwnedByAnotherAccount_returns409() throws Exception {
        // Carlos (DNI 45678912) ya tiene cuenta
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Otro", "documentType", "DNI", "documentNumber", "45678912",
                                "email", "otro.carlos@test.com", "password", "Clave2026",
                                "passwordConfirmation", "Clave2026")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_ALREADY_EXISTS"));
    }

    @Test
    void register_duplicateEmail_returns409() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Duplicado", "documentType", "DNI", "documentNumber", "11223344",
                                "email", ADMIN, "password", "Clave2026", "passwordConfirmation", "Clave2026")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
    }

    @Test
    void register_invalidData_returns400WithFields() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "", "documentType", "DNI", "documentNumber", "123",
                                "email", "no-es-correo", "password", "corta", "passwordConfirmation", "corta")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("documentNumber")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")));
    }

    // ------------------------------------------------------------------ contraseña

    @Test
    void changePassword_revokesOldSessionsAndReturnsNewOne() throws Exception {
        Session session = registerClient();

        String body = mockMvc.perform(withToken(put("/api/v1/auth/me/password"), session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("currentPassword", "Clave2026", "newPassword", "NuevaClave2026")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(withToken(get("/api/v1/auth/me"), session)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", session.refreshToken())))
                .andExpect(status().isUnauthorized());
        String newAccess = com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk());
        login(session.email(), "NuevaClave2026");
    }

    @Test
    void changePassword_wrongCurrentPassword_returns422() throws Exception {
        Session session = registerClient();

        mockMvc.perform(withToken(put("/api/v1/auth/me/password"), session).contentType(MediaType.APPLICATION_JSON)
                        .content(json("currentPassword", "Equivocada1", "newPassword", "NuevaClave2026")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));
    }

    @Test
    void resetPassword_invalidToken_returns422() throws Exception {
        mockMvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(json("token", "token-inexistente", "newPassword", "NuevaClave2026")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));
    }
}
