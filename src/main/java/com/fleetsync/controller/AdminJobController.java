package com.fleetsync.controller;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.scheduler.ManualJob;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Ejecución manual de jobs para pruebas y demos (PRD-09 §7). Solo existe si
 * {@code fleetsync.jobs.manual-trigger-enabled=true} (perfiles dev y test).
 */
@Tag(name = "Admin: jobs (dev)")
@RestController
@RequestMapping("/api/v1/admin/jobs")
@ConditionalOnProperty(name = "fleetsync.jobs.manual-trigger-enabled", havingValue = "true")
public class AdminJobController {

    private final Map<String, ManualJob> jobs;

    public AdminJobController(List<ManualJob> jobs) {
        this.jobs = jobs.stream().collect(Collectors.toMap(ManualJob::name, Function.identity()));
    }

    @Operation(summary = "Listar jobs ejecutables", description = "Rol ADMINISTRADOR. Solo perfil dev.")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @GetMapping
    public List<String> list() {
        return jobs.keySet().stream().sorted().toList();
    }

    @Operation(summary = "Ejecutar un job ahora", description = "Rol ADMINISTRADOR. Solo perfil dev. Usa el mismo lock que la ejecución programada.")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PostMapping("/{jobName}/run")
    public Map<String, Object> run(@PathVariable String jobName) {
        ManualJob job = jobs.get(jobName);
        if (job == null) {
            throw new ResourceNotFoundException("Job no encontrado: " + jobName);
        }
        return Map.of("job", jobName, "executed", job.runNow());
    }
}
