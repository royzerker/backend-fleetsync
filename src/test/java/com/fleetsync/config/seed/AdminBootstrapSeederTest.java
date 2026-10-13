package com.fleetsync.config.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Role;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.repository.UserAccountRepository;

/** Primer administrador por variables de entorno (etapa 12): solo si no hay ninguno y la configuración es válida. */
class AdminBootstrapSeederTest {

    private final UserAccountRepository userRepository = mock(UserAccountRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    @BeforeEach
    void setUp() {
        when(roleRepository.findByCode(RoleCode.ADMINISTRADOR)).thenReturn(Optional.of(new Role()));
        when(passwordEncoder.encode(any())).thenReturn("hash");
    }

    @Test
    void seed_withoutAdminAndValidVariables_createsAdmin() {
        when(userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR)).thenReturn(0L);

        seeder(" Jefe@Empresa.pe ", "una-clave-larga-2026").seed();

        ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("jefe@empresa.pe");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hash");
    }

    @Test
    void seed_withExistingAdmin_doesNothing() {
        when(userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR)).thenReturn(1L);

        seeder("jefe@empresa.pe", "una-clave-larga-2026").seed();

        verify(userRepository, never()).save(any());
    }

    @Test
    void seed_withShortPasswordOrMissingVariables_doesNothing() {
        when(userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR)).thenReturn(0L);

        seeder("jefe@empresa.pe", "corta").seed();
        seeder(null, null).seed();

        verify(userRepository, never()).save(any());
    }

    private AdminBootstrapSeeder seeder(String email, String password) {
        FleetsyncProperties properties = mock(FleetsyncProperties.class);
        when(properties.seed()).thenReturn(new FleetsyncProperties.Seed(false, null, email, password));
        return new AdminBootstrapSeeder(properties, userRepository, roleRepository, passwordEncoder);
    }
}
