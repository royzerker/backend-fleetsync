package com.fleetsync.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-01 HU-01-09 y caso de prueba 7 (cambio de permisos aplica en la siguiente petición). */
class RolePermissionIT extends AbstractWebIntegrationTest {

    @Test
    void listRoles_returnsFourRolesWithPermissions() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/roles"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[?(@.code == 'ADMINISTRADOR')].editable").value(false))
                .andExpect(jsonPath("$[?(@.code == 'CLIENTE')].permissions[*]", hasItem("contract.request")));
    }

    @Test
    void listPermissions_groupedByModuleInCatalogOrder() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/permissions"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)))
                .andExpect(jsonPath("$[0].module").value("SEGURIDAD"))
                .andExpect(jsonPath("$[9].module").value("REPORTES"));
    }

    @Test
    void updatePermissions_takesEffectOnNextRequest() throws Exception {
        Session admin = login(ADMIN);
        String rolesBody = mockMvc.perform(withToken(get("/api/v1/roles"), admin))
                .andReturn().getResponse().getContentAsString();
        String financeId = JsonPath.<List<String>>read(rolesBody, "$[?(@.code == 'FINANZAS')].id").get(0);
        List<String> original = JsonPath.read(rolesBody, "$[?(@.code == 'FINANZAS')].permissions[*]");

        Session finance = login(FINANZAS);
        mockMvc.perform(withToken(get("/api/v1/users"), finance)).andExpect(status().isForbidden());

        try {
            List<String> withUserRead = new ArrayList<>(original);
            withUserRead.add("user.read");
            mockMvc.perform(withToken(put("/api/v1/roles/{id}/permissions", financeId), admin)
                            .contentType(MediaType.APPLICATION_JSON).content(json("permissionCodes", withUserRead)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.permissions", hasItem("user.read")));

            // Mismo token, siguiente petición: el permiso ya aplica (caché invalidada)
            mockMvc.perform(withToken(get("/api/v1/users"), finance)).andExpect(status().isOk());
        } finally {
            mockMvc.perform(withToken(put("/api/v1/roles/{id}/permissions", financeId), admin)
                            .contentType(MediaType.APPLICATION_JSON).content(json("permissionCodes", original)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(withToken(get("/api/v1/users"), finance)).andExpect(status().isForbidden());
    }

    @Test
    void updatePermissions_adminRole_returns422() throws Exception {
        Session admin = login(ADMIN);
        String rolesBody = mockMvc.perform(withToken(get("/api/v1/roles"), admin))
                .andReturn().getResponse().getContentAsString();
        String adminRoleId = JsonPath.<List<String>>read(rolesBody, "$[?(@.code == 'ADMINISTRADOR')].id").get(0);

        mockMvc.perform(withToken(put("/api/v1/roles/{id}/permissions", adminRoleId), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json("permissionCodes", List.of("user.read"))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ADMIN_ROLE_IMMUTABLE"));
    }

    @Test
    void updatePermissions_unknownCode_returns422() throws Exception {
        Session admin = login(ADMIN);
        String rolesBody = mockMvc.perform(withToken(get("/api/v1/roles"), admin))
                .andReturn().getResponse().getContentAsString();
        String clientRoleId = JsonPath.<List<String>>read(rolesBody, "$[?(@.code == 'CLIENTE')].id").get(0);

        mockMvc.perform(withToken(put("/api/v1/roles/{id}/permissions", clientRoleId), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("permissionCodes", List.of("rental.browse", "vehicle.fly"))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNKNOWN_PERMISSION"));
    }
}
