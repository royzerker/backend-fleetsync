package com.fleetsync.dto.response;

import java.time.Instant;

/** Enlace de restablecimiento de un solo uso; se muestra una única vez (PRD-01 HU-01-08). */
public record PasswordResetLinkResponse(String resetUrl, Instant expiresAt) {
}
