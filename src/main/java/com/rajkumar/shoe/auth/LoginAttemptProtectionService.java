package com.rajkumar.shoe.auth;

import com.rajkumar.shoe.Models.OtpVerification;
import com.rajkumar.shoe.Models.OtpVerifications;
import com.rajkumar.shoe.Models.Users;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class LoginAttemptProtectionService {
    private static final String PURPOSE = "LOGIN_ATTEMPT";

    private final Users users;
    private final OtpVerifications verifications;
    private final int maxAttempts;
    private final int lockMinutes;

    public LoginAttemptProtectionService(Users users, OtpVerifications verifications,
            @Value("${app.auth.login-max-attempts:5}") int maxAttempts,
            @Value("${app.auth.login-lock-minutes:5}") int lockMinutes) {
        this.users = users;
        this.verifications = verifications;
        this.maxAttempts = Math.min(20, Math.max(1, maxAttempts));
        this.lockMinutes = Math.min(60, Math.max(1, lockMinutes));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureUnlocked(Long userId, String targetHash) {
        lockUser(userId);
        OtpVerification attempt = findAttempt(targetHash);
        if (attempt == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (attempt.lockedUntil == null) {
            return;
        }
        if (attempt.lockedUntil.isAfter(now)) {
            long seconds = Math.max(1, Duration.between(now, attempt.lockedUntil).toSeconds());
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many unsuccessful sign-in attempts. Try again in " + seconds + " seconds.");
        }
        attempt.attempts = 0;
        attempt.lockedUntil = null;
        attempt.createdAt = now;
        attempt.expiresAt = now.plusDays(1);
        verifications.save(attempt);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordFailedAttempt(Long userId, String targetHash) {
        lockUser(userId);
        OtpVerification attempt = findAttempt(targetHash);
        LocalDateTime now = LocalDateTime.now();
        if (attempt == null) {
            attempt = new OtpVerification();
            attempt.targetValue = targetHash;
            attempt.purpose = PURPOSE;
            attempt.otpHash = targetHash;
            attempt.createdAt = now;
            attempt.expiresAt = now.plusDays(1);
            attempt.attempts = 0;
        }
        if (attempt.lockedUntil != null && attempt.lockedUntil.isAfter(now)) {
            return true;
        }
        if (attempt.lockedUntil != null) {
            attempt.attempts = 0;
            attempt.lockedUntil = null;
        }
        attempt.attempts++;
        boolean locked = attempt.attempts >= maxAttempts;
        if (locked) {
            attempt.attempts = 0;
            attempt.lockedUntil = now.plusMinutes(lockMinutes);
        }
        attempt.createdAt = now;
        attempt.expiresAt = now.plusDays(1);
        verifications.save(attempt);
        return locked;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clearFailedAttempts(Long userId, String targetHash) {
        lockUser(userId);
        OtpVerification attempt = findAttempt(targetHash);
        if (attempt == null) {
            return;
        }
        attempt.attempts = 0;
        attempt.lockedUntil = null;
        attempt.createdAt = LocalDateTime.now();
        attempt.expiresAt = attempt.createdAt.plusDays(1);
        verifications.save(attempt);
    }

    private OtpVerification findAttempt(String targetHash) {
        return verifications.findByTargetValueAndPurposeForUpdate(targetHash, PURPOSE).orElse(null);
    }

    private void lockUser(Long userId) {
        users.findByIdForUpdate(userId)
            .orElseThrow(() -> new IllegalStateException("Account disappeared during login attempt tracking."));
    }
}
