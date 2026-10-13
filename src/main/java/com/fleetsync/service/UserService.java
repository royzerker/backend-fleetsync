package com.fleetsync.service;

import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.UserCreateRequest;
import com.fleetsync.dto.request.UserUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.PasswordResetLinkResponse;
import com.fleetsync.dto.response.UserResponse;
import com.fleetsync.entity.enums.RoleCode;

public interface UserService {
    PageResponse<UserResponse> list(RoleCode role, Boolean active, String query, Pageable pageable);

    UserResponse get(UUID id);

    UserResponse create(UserCreateRequest request);

    UserResponse update(UUID id, UserUpdateRequest request);

    UserResponse setActive(UUID id, boolean active, UUID actorId);

    PasswordResetLinkResponse createPasswordResetLink(UUID id);
}
