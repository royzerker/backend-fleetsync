package com.fleetsync.config.seed;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Primer ADMINISTRADOR de una instalación sin datos demo (prod): se crea solo si no
 * existe ninguno y están definidos {@code ADMIN_BOOTSTRAP_EMAIL} y
 * {@code ADMIN_BOOTSTRAP_PASSWORD}. Después conviene cambiar la contraseña y quitar
 * las variables. Nunca registra la contraseña en logs.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrapSeeder {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private final FleetsyncProperties properties;
    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void seed() {
        if (userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR) > 0) {
            return;
        }
        String email = properties.seed().adminEmail();
        String password = properties.seed().adminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.warn("No hay ningún ADMINISTRADOR activo: define ADMIN_BOOTSTRAP_EMAIL y ADMIN_BOOTSTRAP_PASSWORD para crearlo");
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            log.error("ADMIN_BOOTSTRAP_PASSWORD debe tener al menos {} caracteres; no se creó el administrador",
                    MIN_PASSWORD_LENGTH);
            return;
        }
        if (userRepository.existsByEmailIgnoreCase(email.trim())) {
            log.error("ADMIN_BOOTSTRAP_EMAIL ya pertenece a otro usuario; no se creó el administrador");
            return;
        }
        UserAccount admin = new UserAccount();
        admin.setRole(roleRepository.findByCode(RoleCode.ADMINISTRADOR).orElseThrow());
        admin.setEmail(email.trim().toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setFullName("Administrador");
        userRepository.save(admin);
        log.info("Administrador inicial creado ({})", admin.getEmail());
    }
}
