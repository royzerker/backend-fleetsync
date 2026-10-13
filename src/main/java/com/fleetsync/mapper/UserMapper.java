package com.fleetsync.mapper;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.UserResponse;
import com.fleetsync.entity.UserAccount;

@Component
public class UserMapper {

    /** Requiere el rol cargado (usar consultas con {@code @EntityGraph("role")}). */
    public UserResponse toResponse(UserAccount user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole().getCode(),
                user.isActive(),
                user.getLastLoginAt(),
                user.getCreatedAt());
    }
}
