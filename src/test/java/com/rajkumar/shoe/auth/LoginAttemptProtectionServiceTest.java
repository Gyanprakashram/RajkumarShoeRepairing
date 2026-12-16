package com.rajkumar.shoe.auth;

import com.rajkumar.shoe.Models.AppUser;
import com.rajkumar.shoe.Models.OtpVerification;
import com.rajkumar.shoe.Models.OtpVerifications;
import com.rajkumar.shoe.Models.Users;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoginAttemptProtectionServiceTest {
    @Test
    void createsTemporaryLockAfterConfiguredFailures() {
        Users users = mock(Users.class);
        OtpVerifications verifications = mock(OtpVerifications.class);
        AtomicReference<OtpVerification> storedAttempt = new AtomicReference<>();
        AppUser user = new AppUser();
        user.id = 42L;
        when(users.findByIdForUpdate(42L)).thenReturn(Optional.of(user));
        when(verifications.findByTargetValueAndPurposeForUpdate("target-hash", "LOGIN_ATTEMPT"))
            .thenAnswer(invocation -> Optional.ofNullable(storedAttempt.get()));
        when(verifications.save(any(OtpVerification.class))).thenAnswer(invocation -> {
            OtpVerification attempt = invocation.getArgument(0);
            storedAttempt.set(attempt);
            return attempt;
        });
        LoginAttemptProtectionService protection = new LoginAttemptProtectionService(users, verifications, 3, 5);

        assertFalse(protection.recordFailedAttempt(42L, "target-hash"));
        assertFalse(protection.recordFailedAttempt(42L, "target-hash"));
        assertTrue(protection.recordFailedAttempt(42L, "target-hash"));

        assertNotNull(storedAttempt.get().lockedUntil);
        verify(users, org.mockito.Mockito.times(3)).findByIdForUpdate(42L);
        verify(verifications, org.mockito.Mockito.times(3))
            .findByTargetValueAndPurposeForUpdate("target-hash", "LOGIN_ATTEMPT");
    }
}
