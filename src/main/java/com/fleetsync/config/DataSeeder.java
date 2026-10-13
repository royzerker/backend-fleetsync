package com.fleetsync.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import com.fleetsync.config.seed.AdminBootstrapSeeder;
import com.fleetsync.config.seed.DemoDataSeeder;
import com.fleetsync.config.seed.ReferenceDataSeeder;
import com.fleetsync.config.seed.SecuritySeeder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Carga inicial de datos (CLAUDE.md §5.3). Idempotente: ejecutarlo varias
 * veces no duplica registros.
 * <ul>
 * <li>Catálogos obligatorios: siempre, en todos los perfiles.</li>
 * <li>Datos de demostración: solo con el perfil dev o test y {@code SEED_DEMO_DATA=true}.</li>
 * <li>Primer ADMINISTRADOR si no hay ninguno: {@code ADMIN_BOOTSTRAP_EMAIL} / {@code ADMIN_BOOTSTRAP_PASSWORD}.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final FleetsyncProperties properties;
    private final Environment environment;
    private final SecuritySeeder securitySeeder;
    private final ReferenceDataSeeder referenceDataSeeder;
    private final DemoDataSeeder demoDataSeeder;
    private final AdminBootstrapSeeder adminBootstrapSeeder;

    @Override
    public void run(String... args) {
        securitySeeder.seed();
        referenceDataSeeder.seed();
        seedDemoData();
        // Después del demo: en dev el admin del seed ya existe y no se crea otro.
        adminBootstrapSeeder.seed();
    }

    private void seedDemoData() {
        if (!properties.seed().demoData()) {
            return;
        }
        if (!environment.acceptsProfiles(Profiles.of("dev", "test"))) {
            log.warn("SEED_DEMO_DATA=true se ignora fuera de los perfiles dev/test");
            return;
        }
        String password = properties.seed().defaultPassword();
        if (password == null || password.isBlank()) {
            log.warn("Datos de demostración omitidos: SEED_DEFAULT_PASSWORD no está definido");
            return;
        }
        demoDataSeeder.seed();
        log.info("Datos de demostración verificados");
    }
}
