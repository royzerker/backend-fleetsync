package com.fleetsync.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.PasswordResetToken;
import com.fleetsync.entity.UserAccount;

import jakarta.persistence.LockModeType;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** Invalida los enlaces anteriores sin usar al generar uno nuevo. */
    @Modifying
    @Query("update PasswordResetToken t set t.usedAt = :now where t.userAccount = :user and t.usedAt is null")
    int invalidateUnusedByUser(UserAccount user, Instant now);

    @Modifying
    @Query("delete from PasswordResetToken t where t.expiresAt < :now or t.usedAt is not null")
    int deleteUsedOrExpired(Instant now);
}
