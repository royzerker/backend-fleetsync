package com.fleetsync.dto.request;

import com.fleetsync.dto.validation.ValidPassword;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @ValidPassword String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[***]";
    }
}
