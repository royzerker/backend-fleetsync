package com.fleetsync.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

class GlobalExceptionHandlerTest {
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void resourceNotFound_returns404WithCode() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/test/vehicles/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Vehículo no encontrado: " + id))
                .andExpect(jsonPath("$.instance").value("/test/vehicles/" + id));
    }

    @Test
    void invalidBody_returns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/test/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plate\":\"\",\"dailyRate\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'plate')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'dailyRate')]").exists());
    }

    @Test
    void malformedJson_returns400WithCode() throws Exception {
        mockMvc.perform(post("/test/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void businessRule_returns422WithBusinessCode() throws Exception {
        mockMvc.perform(get("/test/business"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CLIENT_DELINQUENT"))
                .andExpect(jsonPath("$.detail").value("El cliente tiene facturas vencidas."));
    }

    @Test
    void conflict_returns409WithBusinessCode() throws Exception {
        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_ALREADY_EXISTS"));
    }

    @Test
    void optimisticLock_returns409ConcurrentModification() throws Exception {
        mockMvc.perform(get("/test/optimistic"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void accessDenied_returns403() throws Exception {
        mockMvc.perform(get("/test/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void unexpectedError_returns500WithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail", not(containsString("secreto"))));
    }

    record VehicleTestRequest(@NotBlank String plate, @Positive int dailyRate) {
    }

    @Test
    void invalidSort_returns400InsteadOf500() throws Exception {
        mockMvc.perform(get("/test/sort"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SORT"));
    }

    @Test
    void otherDataAccessMisuse_staysInternalError() throws Exception {
        mockMvc.perform(get("/test/misuse"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    @RestController
    static class TestController {
        @GetMapping("/test/vehicles/{id}")
        String findVehicle(@PathVariable UUID id) {
            throw ResourceNotFoundException.of("Vehículo", id);
        }

        @PostMapping("/test/vehicles")
        String createVehicle(@Valid @RequestBody VehicleTestRequest request) {
            return "ok";
        }

        @GetMapping("/test/business")
        String business() {
            throw new BusinessRuleException("CLIENT_DELINQUENT", "El cliente tiene facturas vencidas.");
        }

        @GetMapping("/test/conflict")
        String conflict() {
            throw new ConflictException("PLATE_ALREADY_EXISTS", "Ya existe un vehículo con la placa ABC-123.");
        }

        @GetMapping("/test/optimistic")
        String optimistic() {
            throw new OptimisticLockingFailureException("version mismatch");
        }

        @GetMapping("/test/forbidden")
        String forbidden() {
            throw new AccessDeniedException("denied");
        }

        @GetMapping("/test/sort")
        String sort() {
            throw new InvalidDataAccessApiUsageException("Sort expression '[\"string\"]: ASC' must only contain property references");
        }

        @GetMapping("/test/misuse")
        String misuse() {
            throw new InvalidDataAccessApiUsageException("Otro uso indebido de la capa de datos");
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("detalle secreto interno");
        }
    }
}
