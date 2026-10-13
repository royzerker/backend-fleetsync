package com.fleetsync.security;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.repository.ClientRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ClientScope {
    private final CurrentUserProvider currentUserProvider;
    private final ClientRepository clientRepository;

    public Optional<UUID> restrictedClientId() {
        UserPrincipal user = currentUserProvider.get();
        if (user.role() != RoleCode.CLIENTE) {
            return Optional.empty();
        }
        return Optional.of(clientRepository.findByUserAccountId(user.id())
                .orElseThrow(() -> new ResourceNotFoundException("No tienes una ficha de cliente asociada."))
                .getId());
    }

    public void requireAccess(UUID ownerClientId, String resource, Object id) {
        restrictedClientId().filter(clientId -> !clientId.equals(ownerClientId)).ifPresent(clientId -> {
            throw ResourceNotFoundException.of(resource, id);
        });
    }
}
