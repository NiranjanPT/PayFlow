package com.payflow.security;

import com.payflow.exception.TooManyAttemptsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CredentialAttemptLimiterTest {

    @Test
    void pinFailuresExpireAndAreScopedToTheAccount() {
        Clock clock = mock(Clock.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        when(clock.instant()).thenReturn(now);
        CredentialAttemptLimiter limiter = new CredentialAttemptLimiter(clock);

        for (int attempt = 0; attempt < 4; attempt++) {
            assertFalse(limiter.verifyPin(1L, () -> false));
        }
        assertTrue(limiter.verifyPin(1L, () -> true));
        assertFalse(limiter.verifyPin(1L, () -> false));
        TooManyAttemptsException blocked = assertThrows(TooManyAttemptsException.class,
                () -> limiter.verifyPin(1L, () -> true));
        assertEquals(300, blocked.getRetryAfterSeconds());
        assertTrue(limiter.verifyPin(2L, () -> true));

        when(clock.instant()).thenReturn(now.plus(Duration.ofMinutes(5)));
        assertTrue(limiter.verifyPin(1L, () -> true));
    }
}
