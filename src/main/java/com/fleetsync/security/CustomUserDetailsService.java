package com.fleetsync.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.fleetsync.entity.UserAccount;
import com.fleetsync.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {
    private final UserAccountRepository userRepository;
    private final PermissionCacheService permissionCacheService;

    @Override
    public UserDetails loadUserByUsername(String email) {
        UserAccount user = userRepository.findWithRoleByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        return UserPrincipal.forCredentials(user, permissionCacheService.permissionsOf(user.getRole().getCode()));
    }
}
