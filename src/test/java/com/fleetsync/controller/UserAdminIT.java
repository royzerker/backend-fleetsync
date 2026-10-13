package com.fleetsync.controller;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-01 HU-01-07 y HU-01-08. */
class UserAdminIT extends AbstractWebIntegrationTest {

    @Test
    void list_withoutRoleFilter_excludesClients() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/users").param("size", "100"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].role", everyItem(not("CLIENTE"))))
                .andExpect(jsonPath("$.content[*].email", not(org.hamcrest.Matchers.hasItem(CLIENTE))));
    }

    @Test
    void list_asClient_returns403() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/users"), login(CLIENTE))).andExpect(status().isForbidden());
    }

    @Test
    void create_thenNewUserCanLogin() throws Exception {
        String email = "nuevo.operador." + System.nanoTime() + "@fleetsync.com";

        mockMvc.perform(withToken(post("/api/v1/users"), login(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Nuevo Operador", "email", email, "phone", "987111222",
                                "role", "OPERADOR", "password", "Operador2026")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("OPERADOR"))
                .andExpect(jsonPath("$.active").value(true));

        login(email, "Operador2026");
    }

    @Test
    void create_clientRole_returns422() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/users"), login(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "X", "email", "x" + System.nanoTime() + "@test.com",
                                "role", "CLIENTE", "password", "Clave2026")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ROLE"));
    }

    @Test
    void deactivate_blocksLoginAndRevokesSessions() throws Exception {
        Session admin = login(ADMIN);
        String userId = createOperator(admin, "desactivar." + System.nanoTime() + "@fleetsync.com");
        String email = JsonPath.read(getUser(admin, userId), "$.email");
        Session operator = login(email, "Operador2026");

        mockMvc.perform(withToken(patch("/api/v1/users/{id}/active", userId), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json("active", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(withToken(get("/api/v1/auth/me"), operator)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json("refreshToken", operator.refreshToken())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", "Operador2026")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivateSelf_returns422() throws Exception {
        Session admin = login(ADMIN);
        String adminId = JsonPath.read(mockMvc.perform(withToken(get("/api/v1/auth/me"), admin))
                .andReturn().getResponse().getContentAsString(), "$.id");

        mockMvc.perform(withToken(patch("/api/v1/users/{id}/active", adminId), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json("active", false)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CANNOT_DEACTIVATE_SELF"));
    }

    @Test
    void passwordResetLink_allowsSettingNewPasswordOnce() throws Exception {
        Session admin = login(ADMIN);
        String userId = createOperator(admin, "reset." + System.nanoTime() + "@fleetsync.com");
        String email = JsonPath.read(getUser(admin, userId), "$.email");

        String body = mockMvc.perform(withToken(post("/api/v1/users/{id}/password-reset", userId), admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resetUrl", startsWith("http://localhost:4200/reset-password?token=")))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$.resetUrl");
        String token = url.substring(url.indexOf("token=") + "token=".length());

        mockMvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(json("token", token, "newPassword", "Restablecida2026")))
                .andExpect(status().isNoContent());
        login(email, "Restablecida2026");

        mockMvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(json("token", token, "newPassword", "OtraClave2026")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void update_changesRoleAndPermissionsApplyImmediately() throws Exception {
        Session admin = login(ADMIN);
        String userId = createOperator(admin, "rol." + System.nanoTime() + "@fleetsync.com");
        String email = JsonPath.read(getUser(admin, userId), "$.email");
        Session user = login(email, "Operador2026");
        mockMvc.perform(withToken(get("/api/v1/audit-logs"), user)).andExpect(status().isForbidden());

        mockMvc.perform(withToken(put("/api/v1/users/{id}", userId), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Ahora Admin", "role", "ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMINISTRADOR"));

        mockMvc.perform(withToken(get("/api/v1/audit-logs"), user)).andExpect(status().isOk());
    }

    private String createOperator(Session admin, String email) throws Exception {
        String body = mockMvc.perform(withToken(post("/api/v1/users"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Operador Temporal", "email", email, "role", "OPERADOR",
                                "password", "Operador2026")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String getUser(Session admin, String id) throws Exception {
        return mockMvc.perform(withToken(get("/api/v1/users/{id}", id), admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}
