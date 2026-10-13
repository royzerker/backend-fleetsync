package com.fleetsync.dto.request;

import com.fleetsync.dto.validation.ValidPassword;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank @Size(max = 100) String token,
        @ValidPassword String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[***]";
    }
}
