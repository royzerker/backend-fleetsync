package com.fleetsync.dto.response;

import java.time.Instant;

public record PasswordResetLinkResponse(String resetUrl, Instant expiresAt) {
}
