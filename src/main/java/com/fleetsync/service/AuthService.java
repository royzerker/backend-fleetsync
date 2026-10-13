package com.fleetsync.service;

import com.fleetsync.dto.request.ChangePasswordRequest;
import com.fleetsync.dto.request.LoginRequest;
import com.fleetsync.dto.request.RefreshTokenRequest;
import com.fleetsync.dto.request.RegisterRequest;
import com.fleetsync.dto.request.ResetPasswordRequest;
import com.fleetsync.dto.response.AuthResponse;
import com.fleetsync.dto.response.CurrentUserResponse;
import com.fleetsync.security.UserPrincipal;

public interface AuthService {
    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse refresh(RefreshTokenRequest request);

    void logout(UserPrincipal principal, RefreshTokenRequest request);

    CurrentUserResponse currentUser(UserPrincipal principal);

    AuthResponse changePassword(UserPrincipal principal, ChangePasswordRequest request);

    void resetPassword(ResetPasswordRequest request);
}
