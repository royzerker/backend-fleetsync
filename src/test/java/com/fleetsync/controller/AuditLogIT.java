package com.fleetsync.controller;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import com.fleetsync.support.AbstractWebIntegrationTest;

/** PRD-01 HU-01-10 y RN-01-12. */
class AuditLogIT extends AbstractWebIntegrationTest {

    @Test
    void login_isAuditedAndFilterable() throws Exception {
        Session admin = login(ADMIN);
        login(OPERADOR);

        mockMvc.perform(withToken(get("/api/v1/audit-logs").param("action", "LOGIN"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.content[*].action", everyItem(is("LOGIN"))))
                .andExpect(jsonPath("$.content[0].userEmail").isNotEmpty());
    }

    @Test
    void registration_auditDoesNotContainSecrets() throws Exception {
        registerClient();

        mockMvc.perform(withToken(get("/api/v1/audit-logs").param("action", "CREATE")
                        .param("entityName", "user_account"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].newValues.role").value("CLIENTE"))
                .andExpect(content().string(not(containsString("password"))))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    @Test
    void search_withoutAuditPermission_returns403() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/audit-logs"), login(FINANZAS))).andExpect(status().isForbidden());
    }
}
