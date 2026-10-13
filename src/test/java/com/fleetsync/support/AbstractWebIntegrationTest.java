package com.fleetsync.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.json.JsonMapper;

/**
 * Base de pruebas de integración HTTP: contexto completo + MockMvc + helpers de
 * autenticación con los usuarios del seed (contraseña de {@code application-test.properties}).
 */
@AutoConfigureMockMvc
public abstract class AbstractWebIntegrationTest extends AbstractIntegrationTest {

    protected static final String SEED_PASSWORD = "Demo-Test-2026";
    protected static final String ADMIN = "admin@fleetsync.com";
    protected static final String OPERADOR = "operador@fleetsync.com";
    protected static final String FINANZAS = "finanzas@fleetsync.com";
    protected static final String CLIENTE = "carlos@mail.com";

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JsonMapper jsonMapper;

    public record Session(String accessToken, String refreshToken, String email) {
    }

    protected Session login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Session(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"), email);
    }

    protected Session login(String email) throws Exception {
        return login(email, SEED_PASSWORD);
    }

    /** Registra un cliente nuevo con correo y DNI únicos y devuelve su sesión. */
    protected Session registerClient() throws Exception {
        int n = SEQUENCE.incrementAndGet();
        String email = "cliente" + n + "-" + System.nanoTime() + "@test.com";
        String dni = String.format("%08d", ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));
        String body = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("fullName", "Cliente Prueba " + n, "documentType", "DNI", "documentNumber", dni,
                                "email", email, "password", "Clave2026", "passwordConfirmation", "Clave2026")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Session(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"), email);
    }

    /** Agrega el Bearer token; sirve para peticiones normales y multipart. */
    protected static <B extends AbstractMockHttpServletRequestBuilder<B>> B withToken(B request, Session session) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken());
    }

    /** JSON a partir de pares clave/valor. */
    protected String json(Object... keyValues) {
        var map = new java.util.LinkedHashMap<String, Object>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return jsonMapper.writeValueAsString(map);
    }
}
