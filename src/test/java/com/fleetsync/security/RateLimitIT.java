package com.fleetsync.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.fleetsync.support.AbstractWebIntegrationTest;

/** CLAUDE.md §6.6–6.7: límites por tipo de operación, con contadores en Redis. */
@TestPropertySource(properties = {
        "fleetsync.rate-limit.auth-per-minute=3",
        "fleetsync.rate-limit.api-per-minute=5"
})
class RateLimitIT extends AbstractWebIntegrationTest {

    @Test
    void authEndpoints_overLimitPerIp_return429WithRetryAfter() throws Exception {
        RequestPostProcessor ip = fromIp("10.0.0.1");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/login").with(ip).contentType(MediaType.APPLICATION_JSON)
                            .content(json("email", "nadie@test.com", "password", "Incorrecta1")))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login").with(ip).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", "nadie@test.com", "password", "Incorrecta1")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"))
                .andExpect(header().exists("Retry-After"));

        // Otra IP no se ve afectada
        mockMvc.perform(post("/api/v1/auth/login").with(fromIp("10.0.0.2")).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", "nadie@test.com", "password", "Incorrecta1")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiEndpoints_overLimitPerUser_return429() throws Exception {
        Session session = login(ADMIN, SEED_PASSWORD, fromIp("10.0.1.1"));
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(withToken(get("/api/v1/auth/me"), session)).andExpect(status().isOk());
        }

        mockMvc.perform(withToken(get("/api/v1/auth/me"), session))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    private Session login(String email, String password, RequestPostProcessor ip) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login").with(ip).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Session(com.jayway.jsonpath.JsonPath.read(body, "$.accessToken"),
                com.jayway.jsonpath.JsonPath.read(body, "$.refreshToken"), email);
    }

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
