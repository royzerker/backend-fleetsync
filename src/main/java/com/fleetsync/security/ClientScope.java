package com.fleetsync.security;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.repository.ClientRepository;

import lombok.RequiredArgsConstructor;

/**
 * Autorización a nivel de recurso (CLAUDE.md §6.5): un CLIENTE solo ve sus
 * contratos, facturas y pagos. Los services filtran sus consultas con
 * {@link #restrictedClientId()} y responden 404 si el recurso es ajeno.
 */
@Component
@RequiredArgsConstructor
public class ClientScope {

    private final CurrentUserProvider currentUserProvider;
    private final ClientRepository clientRepository;

    /**
     * Cliente al que se limita la consulta: el del usuario si es CLIENTE, vacío si es
     * personal (ve todo según sus permisos).
     */
    public Optional<UUID> restrictedClientId() {
        UserPrincipal user = currentUserProvider.get();
        if (user.role() != RoleCode.CLIENTE) {
            return Optional.empty();
        }
        return Optional.of(clientRepository.findByUserAccountId(user.id())
                .orElseThrow(() -> new ResourceNotFoundException("No tienes una ficha de cliente asociada."))
                .getId());
    }

    /** 404 si el usuario es CLIENTE y el recurso pertenece a otro cliente. */
    public void requireAccess(UUID ownerClientId, String resource, Object id) {
        restrictedClientId().filter(clientId -> !clientId.equals(ownerClientId)).ifPresent(clientId -> {
            throw ResourceNotFoundException.of(resource, id);
        });
    }
}
